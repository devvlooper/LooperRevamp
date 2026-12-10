package com.looper.music.playback

import com.looper.music.data.db.SongDao
import com.looper.music.data.db.SongEntity
import com.looper.music.features.online.OnlineApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Lightweight query descriptor for finding related tracks for a specific song.
 * Mirrors `RelatedSongQuery` from `related_songs_provider.dart`.
 */
data class RelatedSongQuery(
    val path: String,
    val title: String,
    val artist: String? = null,
    val album: String? = null,
    val genre: String? = null,
    val videoId: String? = null,
    val isOnline: Boolean = false,
) {
    override fun equals(other: Any?): Boolean =
        this === other || (other is RelatedSongQuery && path == other.path)

    override fun hashCode(): Int = path.hashCode()

    companion object {
        fun fromSong(song: SongEntity): RelatedSongQuery {
            val vid = song.videoId ?: if (song.isOnline && song.path.startsWith("yt:")) {
                song.path.removePrefix("yt:")
            } else {
                null
            }
            return RelatedSongQuery(
                path = song.path,
                title = song.title,
                artist = song.artist,
                album = song.album,
                genre = song.genre,
                videoId = vid,
                isOnline = song.isOnline,
            )
        }
    }
}

/**
 * Discovers related / similar songs matching the currently playing song.
 * Uses online radio when [onlineActive] is true, falling back to local
 * artist/album/genre matching.
 * Mirrors `relatedSongsProvider` from `related_songs_provider.dart`.
 */
@Singleton
class RelatedSongsProvider @Inject constructor(
    private val songDao: SongDao,
    private val onlineApi: OnlineApi,
) {
    suspend fun findRelated(
        query: RelatedSongQuery,
        onlineActive: Boolean = false,
    ): List<SongEntity> = withContext(Dispatchers.IO) {
        val seenPaths = hashSetOf(query.path)
        val results = mutableListOf<SongEntity>()

        if (onlineActive) {
            runCatching {
                var seedId = query.videoId
                if (seedId.isNullOrEmpty() && query.title.isNotBlank()) {
                    val searchQuery = "${query.title} ${query.artist.orEmpty()}".trim()
                    val (found, _) = onlineApi.searchSongs(searchQuery, automatic = true)
                    seedId = found.firstOrNull()?.videoId
                }
                if (!seedId.isNullOrEmpty()) {
                    val radioSongs = onlineApi.radio(seedId, automatic = true)
                    for (song in radioSongs) {
                        val entity = song.toSongEntity()
                        if (seenPaths.add(entity.path)) {
                            results += entity
                        }
                    }
                }
            }
        }

        if (results.size >= 5) return@withContext results

        runCatching {
            val allSongs = songDao.getAllSongs()
            val artist = query.artist?.trim()
            if (!artist.isNullOrEmpty() && !artist.equals("unknown artist", ignoreCase = true)) {
                allSongs
                    .filter { it.artist?.equals(artist, ignoreCase = true) == true }
                    .forEach { if (seenPaths.add(it.path)) results += it }
            }

            val album = query.album?.trim()
            if (!album.isNullOrEmpty() && !album.equals("unknown album", ignoreCase = true)) {
                allSongs
                    .filter { it.album?.equals(album, ignoreCase = true) == true }
                    .forEach { if (seenPaths.add(it.path)) results += it }
            }

            val genre = query.genre?.trim()
            if (!genre.isNullOrEmpty()) {
                allSongs
                    .filter { it.genre?.equals(genre, ignoreCase = true) == true }
                    .forEach { if (seenPaths.add(it.path)) results += it }
            }

            if (results.size < 5) {
                val pool = allSongs.take(40).shuffled()
                for (song in pool) {
                    if (seenPaths.add(song.path)) {
                        results += song
                        if (results.size >= 20) break
                    }
                }
            }
        }

        results
    }
}
