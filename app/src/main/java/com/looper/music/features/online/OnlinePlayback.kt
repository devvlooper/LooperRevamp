package com.looper.music.features.online

import com.looper.music.data.db.SongDao
import com.looper.music.data.db.SongEntity
import com.looper.music.data.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Collections
import javax.inject.Inject
import javax.inject.Singleton

data class PlayableSource(
    val path: String,
    val userAgent: String? = null,
    val headers: Map<String, String> = emptyMap(),
    val streamed: Boolean = false,
    val loudnessDb: Double? = null,
    val pick: ResolvedStream? = null,
    val codec: String? = null,
    val bitrateKbps: Int? = null,
    val sampleRateHz: Int? = null,
    val bitsPerSample: Int? = null,
    val channels: Int? = null,
)

/**
 * Glue between playback and the online layer:
 * - [sourceFor]: cascade `OfflineOnlineResolver.localTwin` -> `OnlineCache` -> `StreamResolver`
 * - [persist]: persists remote (`yt:` / `src:`) rows into Room so play counts, listen time,
 *   favorites, and playlist membership survive restarts.
 */
@Singleton
class OnlinePlayback @Inject constructor(
    private val offlineOnlineResolver: OfflineOnlineResolver,
    private val onlineCache: OnlineCache,
    private val streamResolver: StreamResolver,
    private val songDao: SongDao,
    private val settingsRepository: SettingsRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val recentSources = Collections.synchronizedMap(
        object : LinkedHashMap<String, PlayableSource>(MAX_RECENT_SOURCES + 1, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, PlayableSource>?): Boolean =
                size > MAX_RECENT_SOURCES
        },
    )

    fun sourceOf(videoId: String): PlayableSource? = recentSources[videoId]

    private fun remember(videoId: String, source: PlayableSource): PlayableSource {
        recentSources[videoId] = source
        return source
    }

    /**
     * Resolves the playable source for an online (`yt:`) [song]:
     * 1. Local library twin (when `onlinePreferLocal` is true)
     * 2. Complete file in [OnlineCache]
     * 3. Fresh stream URL from [StreamResolver] (and starts background caching if allowed)
     */
    suspend fun sourceFor(
        song: SongEntity,
        allowNetwork: Boolean = true,
    ): PlayableSource {
        val id = song.videoId ?: throw StreamUnavailableException("not an online song")
        val cfg = settingsRepository.settings.first()

        if (cfg.onlinePreferLocal) {
            offlineOnlineResolver.localTwin(song)?.let { twin ->
                return remember(
                    id,
                    PlayableSource(
                        path = twin.path,
                        codec = twin.codec,
                        bitrateKbps = twin.bitrateKbps,
                        sampleRateHz = twin.sampleRateHz,
                    ),
                )
            }
        }

        onlineCache.cachedPath(id)?.let { cached ->
            return remember(id, PlayableSource(path = cached))
        }

        if (!cfg.onlineEnabled || !allowNetwork) {
            throw StreamUnavailableException("online music is turned off")
        }

        val pick = streamResolver.resolve(id)
            ?: throw StreamUnavailableException("no playable stream found for $id")

        val metered = streamResolver.isNetworkMetered()
        if (cfg.onlineCachePlayed && (cfg.onlineCachePlayedOnMobile || !metered)) {
            scope.launch {
                onlineCache.download(
                    videoId = id,
                    song = song,
                    pick = pick,
                    automatic = false,
                )
            }
        }

        val mime = pick.mimeType.lowercase()
        val codec = when {
            mime.contains("opus") -> "OPUS"
            mime.contains("mp4") || mime.contains("m4a") || mime.contains("aac") -> "AAC"
            mime.contains("vorbis") -> "OGG"
            else -> "AUDIO"
        }

        return remember(
            id,
            PlayableSource(
                path = pick.url,
                userAgent = pick.userAgent,
                streamed = true,
                loudnessDb = pick.loudnessDb,
                pick = pick,
                codec = codec,
                bitrateKbps = pick.bitrateBps / 1000,
                sampleRateHz = pick.sampleRate.takeIf { it > 0 },
                channels = pick.channels.takeIf { it > 0 },
            ),
        )
    }

    /**
     * Persists remote (`yt:` / `src:`) rows into Room if they don't already exist, returning
     * rows with populated Room `id`s so play counts, listen time, favorites, and playlists persist.
     */
    suspend fun persist(song: SongEntity): SongEntity = persist(listOf(song)).firstOrNull() ?: song

    suspend fun persist(songs: Iterable<SongEntity>): List<SongEntity> = withContext(Dispatchers.IO) {
        val list = songs.toList()
        if (list.isEmpty()) return@withContext emptyList()

        val remotePaths = list.filter { it.isRemote }.map { it.path }.distinct()
        if (remotePaths.isEmpty()) return@withContext list

        val existingByPath = mutableMapOf<String, SongEntity>()
        for (chunk in remotePaths.chunked(500)) {
            for (row in songDao.getByPaths(chunk)) {
                existingByPath[row.path] = row
            }
        }

        val toInsert = mutableListOf<SongEntity>()
        val seenNewPaths = mutableSetOf<String>()
        val now = System.currentTimeMillis()
        for (s in list) {
            if (s.isRemote && s.id == 0L && !existingByPath.containsKey(s.path) && seenNewPaths.add(s.path)) {
                toInsert += if (s.dateAdded > 0L) s else s.copy(dateAdded = now)
            }
        }

        if (toInsert.isNotEmpty()) {
            songDao.insertIgnore(toInsert)
            for (chunk in toInsert.map { it.path }.chunked(500)) {
                for (row in songDao.getByPaths(chunk)) {
                    existingByPath[row.path] = row
                }
            }
        }

        list.map { s ->
            if (s.isRemote) existingByPath[s.path] ?: s else s
        }
    }

    suspend fun localTwin(song: SongEntity): SongEntity? = offlineOnlineResolver.localTwin(song)

    companion object {
        private const val MAX_RECENT_SOURCES = 32

        fun continuationToAppend(
            requestedFor: String,
            queueThen: Set<String>,
            currentNow: String?,
            queueNow: List<String>,
            fetched: List<SongEntity>,
        ): List<SongEntity> {
            if (currentNow != requestedFor) return emptyList()
            val nowSet = queueNow.toSet()
            if (!nowSet.containsAll(queueThen)) return emptyList()
            val seen = nowSet.toMutableSet()
            return fetched.filter { seen.add(it.path) }
        }
    }
}
