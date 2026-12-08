package com.looper.music.features.online

import com.looper.music.core.preferences.AppJsonStore
import com.looper.music.features.microg.AccountAuth
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class TasteArtist(
    val name: String,
    val browseId: String? = null,
    val thumbnail: String? = null,
)

/**
 * Syncs YouTube Music account library corpus (`FEmusic_library_corpus_artists`,
 * `FEmusic_liked_playlists`, `FEmusic_liked_albums`, `VLLM` / `FEmusic_liked_videos`,
 * `FEmusic_history`, up to 30 pages each) into [AppJsonStore] and provides optimistic
 * local updates.
 */
@Singleton
class AccountDataSync @Inject constructor(
    private val onlineApi: OnlineApi,
    private val accountAuth: AccountAuth,
    private val jsonStore: AppJsonStore,
) {
    private val _revision = MutableStateFlow(0)
    val revision: StateFlow<Int> = _revision.asStateFlow()

    @Volatile
    private var syncing = false

    private fun bumpRevision() {
        _revision.value++
    }

    private suspend fun likedMusic(): OnlineShelf {
        val page = onlineApi.page("VLLM", automatic = true)
        if (page.songs.isEmpty()) error("Liked Music came back empty")
        return OnlineShelf(title = "Liked Music", songs = page.songs)
    }

    suspend fun sync(@Suppress("UNUSED_PARAMETER") force: Boolean = false): List<TasteArtist> {
        val auth = accountAuth.headers()
        if (auth.isEmpty() || syncing) return emptyList()
        syncing = true

        return try {
            val (artistsShelf, playlistsShelf, albumsShelf, favoritesShelf, historyShelf) = coroutineScope {
                val artistsDef = async {
                    runCatching {
                        onlineApi.listItems("FEmusic_library_corpus_artists", "Artists", pages = PAGES, automatic = true)
                    }.getOrElse { OnlineShelf("Artists") }
                }
                val playlistsDef = async {
                    runCatching {
                        onlineApi.listItems("FEmusic_liked_playlists", "Playlists", pages = PAGES, automatic = true)
                    }.getOrElse { OnlineShelf("Playlists") }
                }
                val albumsDef = async {
                    runCatching {
                        onlineApi.listItems("FEmusic_liked_albums", "Albums", pages = PAGES, automatic = true)
                    }.getOrElse { OnlineShelf("Albums") }
                }
                val favDef = async {
                    runCatching { likedMusic() }.getOrElse {
                        runCatching {
                            onlineApi.listItems("FEmusic_liked_videos", "Liked Music", pages = PAGES, automatic = true)
                        }.getOrElse { OnlineShelf("Liked Music") }
                    }
                }
                val historyDef = async {
                    runCatching {
                        onlineApi.listItems("FEmusic_history", "History", pages = PAGES, automatic = true)
                    }.getOrElse { OnlineShelf("History") }
                }
                Tuple5(
                    artistsDef.await(),
                    playlistsDef.await(),
                    albumsDef.await(),
                    favDef.await(),
                    historyDef.await(),
                )
            }

            if (playlistsShelf.collections.isNotEmpty()) {
                jsonStore.putJson(KEY_PLAYLISTS, playlistsShelf.collections)
            }
            if (artistsShelf.collections.isNotEmpty()) {
                jsonStore.putJson(KEY_ARTISTS, artistsShelf.collections)
            }
            if (albumsShelf.collections.isNotEmpty()) {
                jsonStore.putJson(KEY_ALBUMS, albumsShelf.collections)
            }
            if (favoritesShelf.songs.isNotEmpty()) {
                jsonStore.putJson(KEY_FAVORITES, favoritesShelf.songs)
            }
            if (historyShelf.songs.isNotEmpty()) {
                jsonStore.putJson(KEY_HISTORY, historyShelf.songs)
            }

            bumpRevision()

            artistsShelf.collections.map {
                TasteArtist(name = it.title, browseId = it.browseId, thumbnail = it.thumbnail)
            }
        } catch (_: Throwable) {
            emptyList()
        } finally {
            syncing = false
        }
    }

    suspend fun noteFavorite(videoId: String, liked: Boolean, song: OnlineSong? = null) {
        val current = getAccountFavorites()
        val filtered = current.filter { it.videoId != videoId }.toMutableList()
        if (liked) {
            val item = song ?: current.firstOrNull { it.videoId == videoId }
            if (item != null) filtered.add(0, item)
        }
        jsonStore.putJson(KEY_FAVORITES, filtered)
        bumpRevision()
    }

    suspend fun noteArtistSubscription(artist: OnlineCollection, subscribed: Boolean) {
        val current = getAccountArtists()
        val filtered = current.filter {
            it.browseId != artist.browseId && !it.title.equals(artist.title, ignoreCase = true)
        }.toMutableList()
        if (subscribed) {
            filtered.add(0, artist.copy(kind = CollectionKind.ARTIST))
        }
        jsonStore.putJson(KEY_ARTISTS, filtered)
        bumpRevision()
    }

    suspend fun noteAlbumSaved(album: OnlineCollection, saved: Boolean) {
        val current = getAccountAlbums()
        val filtered = current.filter {
            it.browseId != album.browseId && (album.playlistId == null || it.playlistId != album.playlistId)
        }.toMutableList()
        if (saved) {
            filtered.add(0, album.copy(kind = CollectionKind.ALBUM))
        }
        jsonStore.putJson(KEY_ALBUMS, filtered)
        bumpRevision()
    }

    suspend fun notePlaylistSaved(playlist: OnlineCollection, saved: Boolean) {
        val current = getAccountPlaylists()
        val normId = if (playlist.browseId.startsWith("VL")) playlist.browseId else "VL${playlist.browseId}"
        val filtered = current.filter {
            it.browseId != playlist.browseId && it.browseId != normId
        }.toMutableList()
        if (saved) {
            filtered.add(0, playlist.copy(browseId = normId, kind = CollectionKind.PLAYLIST))
        }
        jsonStore.putJson(KEY_PLAYLISTS, filtered)
        bumpRevision()
    }

    suspend fun notePlaylistCreated(playlist: OnlineCollection) =
        notePlaylistSaved(playlist.copy(isOwned = true), saved = true)

    suspend fun notePlaylistRenamed(playlistId: String, title: String) {
        val raw = if (playlistId.startsWith("VL")) playlistId.substring(2) else playlistId
        val vl = "VL$raw"
        val current = getAccountPlaylists()
        val updated = current.map { p ->
            if (p.browseId == playlistId || p.browseId == raw || p.browseId == vl || p.playlistId == raw) {
                p.copy(title = title)
            } else {
                p
            }
        }
        jsonStore.putJson(KEY_PLAYLISTS, updated)
        bumpRevision()
    }

    suspend fun notePlaylistRemoved(playlistId: String) {
        val raw = if (playlistId.startsWith("VL")) playlistId.substring(2) else playlistId
        val vl = "VL$raw"
        val current = getAccountPlaylists()
        val filtered = current.filterNot { p ->
            p.browseId == playlistId || p.browseId == raw || p.browseId == vl || p.playlistId == raw
        }
        jsonStore.putJson(KEY_PLAYLISTS, filtered)
        bumpRevision()
    }

    suspend fun removeHistoryItem(videoId: String) {
        val current = getAccountHistory()
        val filtered = current.filter { it.videoId != videoId }
        jsonStore.putJson(KEY_HISTORY, filtered)
        bumpRevision()
    }

    suspend fun getAccountPlaylists(): List<OnlineCollection> =
        jsonStore.getJson<List<OnlineCollection>>(KEY_PLAYLISTS).orEmpty()

    suspend fun getAccountArtists(): List<OnlineCollection> =
        jsonStore.getJson<List<OnlineCollection>>(KEY_ARTISTS).orEmpty()

    suspend fun getAccountAlbums(): List<OnlineCollection> =
        jsonStore.getJson<List<OnlineCollection>>(KEY_ALBUMS).orEmpty()

    suspend fun getAccountFavorites(): List<OnlineSong> =
        jsonStore.getJson<List<OnlineSong>>(KEY_FAVORITES).orEmpty()

    suspend fun getAccountHistory(): List<OnlineSong> =
        jsonStore.getJson<List<OnlineSong>>(KEY_HISTORY).orEmpty()

    suspend fun clear() {
        jsonStore.remove(KEY_PLAYLISTS)
        jsonStore.remove(KEY_ARTISTS)
        jsonStore.remove(KEY_ALBUMS)
        jsonStore.remove(KEY_FAVORITES)
        jsonStore.remove(KEY_HISTORY)
        bumpRevision()
    }

    private data class Tuple5<A, B, C, D, E>(
        val first: A,
        val second: B,
        val third: C,
        val fourth: D,
        val fifth: E,
    )

    companion object {
        const val KEY_PLAYLISTS = "online_account_playlists_v1"
        const val KEY_ARTISTS = "online_account_artists_v1"
        const val KEY_ALBUMS = "online_account_albums_v1"
        const val KEY_FAVORITES = "online_account_favorites_v1"
        const val KEY_HISTORY = "online_account_history_v1"
        private const val PAGES = 30
    }
}
