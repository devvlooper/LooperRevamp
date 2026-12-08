package com.looper.music.features.online

import com.looper.music.core.preferences.AppJsonStore
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
private data class NotInterestedPayload(
    val songs: List<String> = emptyList(),
    val artists: List<String> = emptyList(),
)

/**
 * Persisted store (`not_interested`) for user "Not interested" signals
 * (hidden `videoId`s and blocked artists).
 */
@Singleton
class NotInterestedStore @Inject constructor(
    private val jsonStore: AppJsonStore,
) {
    private val mutex = Mutex()
    private val hiddenSongIdsSet = ConcurrentHashMap.newKeySet<String>()
    private val blockedArtistsSet = ConcurrentHashMap.newKeySet<String>()

    @Volatile
    private var loaded = false

    suspend fun load() {
        if (loaded) return
        mutex.withLock {
            if (loaded) return
            val payload = jsonStore.getJson<NotInterestedPayload>(STORE_KEY)
            if (payload != null) {
                hiddenSongIdsSet.clear()
                hiddenSongIdsSet.addAll(payload.songs.map { it.trim() }.filter { it.isNotEmpty() })
                blockedArtistsSet.clear()
                blockedArtistsSet.addAll(payload.artists.map { it.trim().lowercase() }.filter { it.isNotEmpty() })
            }
            loaded = true
        }
    }

    val hiddenSongIds: Set<String>
        get() = hiddenSongIdsSet.toSet()

    val blockedArtists: Set<String>
        get() = blockedArtistsSet.toSet()

    suspend fun hideSong(videoId: String) {
        load()
        val id = videoId.trim()
        if (id.isNotEmpty() && hiddenSongIdsSet.add(id)) {
            persist()
        }
    }

    suspend fun unhideSong(videoId: String) {
        load()
        if (hiddenSongIdsSet.remove(videoId.trim())) {
            persist()
        }
    }

    suspend fun blockArtist(artist: String) {
        load()
        val clean = artist.trim().lowercase()
        if (clean.isNotEmpty() && blockedArtistsSet.add(clean)) {
            persist()
        }
    }

    suspend fun unblockArtist(artist: String) {
        load()
        val clean = artist.trim().lowercase()
        if (blockedArtistsSet.remove(clean)) {
            persist()
        }
    }

    fun isSongHidden(videoId: String): Boolean =
        hiddenSongIdsSet.contains(videoId.trim())

    fun isArtistBlocked(artist: String?): Boolean {
        val clean = artist?.trim()?.lowercase()
        return !clean.isNullOrEmpty() && blockedArtistsSet.contains(clean)
    }

    fun isBlocked(song: OnlineSong): Boolean =
        isSongHidden(song.videoId) || isArtistBlocked(song.artist)

    fun filter(songs: Iterable<OnlineSong>): List<OnlineSong> =
        songs.filterNot(::isBlocked)

    private suspend fun persist() {
        jsonStore.putJson(
            STORE_KEY,
            NotInterestedPayload(
                songs = hiddenSongIdsSet.toList(),
                artists = blockedArtistsSet.toList(),
            ),
        )
    }

    companion object {
        private const val STORE_KEY = "not_interested"
    }
}
