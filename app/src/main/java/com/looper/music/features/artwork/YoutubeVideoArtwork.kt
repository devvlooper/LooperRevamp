package com.looper.music.features.artwork

import android.content.Context
import android.net.ConnectivityManager
import android.net.Uri
import com.looper.music.BuildConfig
import com.looper.music.core.defaults.AnimatedArtworkMode
import com.looper.music.core.preferences.AppJsonStore
import com.looper.music.data.db.SongEntity
import com.looper.music.data.settings.SettingsRepository
import com.looper.music.features.online.InnerTubeClients
import com.looper.music.features.online.OnlineApi
import com.looper.music.features.online.StreamResolver
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs
import kotlin.math.roundToLong

data class YoutubeArtworkVideo(
    val videoId: String,
    val userAgent: String,
    val synced: Boolean,
)

@Serializable
private data class CounterpartEntry(
    val v: String = "",
    val at: Long = 0L,
)

/**
 * Resolves a YouTube Music song's own music video as [AnimatedArtwork]
 * (480p on metered networks, 720p on unmetered networks) via [StreamResolver.resolveVideo],
 * skipping UGC uploads and resolving official video counterparts via [OnlineApi.videoCounterpart]
 * cached for 30 days in `AppJsonStore("yt_video_counterpart_v1")`.
 */
@Singleton
class YoutubeVideoArtwork @Inject constructor(
    @ApplicationContext private val context: Context,
    private val streamResolver: StreamResolver,
    private val onlineApi: OnlineApi,
    private val jsonStore: AppJsonStore,
    private val settingsRepository: SettingsRepository,
) {
    private val byUrl = object : LinkedHashMap<String, YoutubeArtworkVideo>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, YoutubeArtworkVideo>?): Boolean =
            size > MAX_RESOLVED_CACHE
    }
    private val resolved = object : LinkedHashMap<String, Pair<AnimatedArtwork, Long>>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Pair<AnimatedArtwork, Long>>?): Boolean {
            if (size > MAX_RESOLVED_CACHE) {
                eldest?.value?.first?.urlSquare?.let { synchronized(byUrl) { byUrl.remove(it) } }
                return true
            }
            return false
        }
    }
    private val noneIds = ConcurrentHashMap.newKeySet<String>()
    private val inFlight = ConcurrentHashMap<String, Deferred<AnimatedArtwork?>>()

    fun infoFor(url: String): YoutubeArtworkVideo? = synchronized(byUrl) { byUrl[url] }

    suspend fun resolve(song: SongEntity): AnimatedArtwork? {
        val videoId = song.videoId ?: return null
        return resolve(videoId = videoId, songDurationMs = song.durationMs)
    }

    suspend fun resolve(
        videoId: String,
        songDurationMs: Long? = null,
    ): AnimatedArtwork? = withContext(Dispatchers.IO) {
        if (!BuildConfig.ENABLE_ONLINE_STREAMING) return@withContext null
        if (videoId.isBlank() || videoId in noneIds) return@withContext null

        val settings = settingsRepository.settings.first()
        if (!settings.enableInternet || !settings.onlineEnabled) return@withContext null
        if (settings.animatedArtworkMode == AnimatedArtworkMode.Never) return@withContext null
        val metered = isNetworkMetered()
        if (settings.animatedArtworkMode == AnimatedArtworkMode.WifiOnly && metered) {
            return@withContext null
        }

        val now = System.currentTimeMillis()
        synchronized(resolved) {
            resolved[videoId]?.let { (art, expiresAtMs) ->
                if (now < expiresAtMs) return@withContext art
            }
        }

        inFlight[videoId]?.let { return@withContext it.await() }
        val deferred = async {
            performResolve(videoId, songDurationMs, maxHeight = if (metered) 480 else 720)
        }
        inFlight[videoId] = deferred
        try {
            deferred.await()
        } finally {
            inFlight.remove(videoId, deferred)
        }
    }

    private suspend fun performResolve(
        videoId: String,
        songDurationMs: Long?,
        maxHeight: Int,
    ): AnimatedArtwork? {
        var resolvedVideoId = videoId
        var pick = runCatching {
            streamResolver.resolveVideoPick(videoId, maxHeight = maxHeight)
        }.getOrNull() ?: return null

        if (pick.musicVideoType == MUSIC_VIDEO_TYPE_UGC) {
            noneIds += videoId
            return null
        }

        if (pick.isStillCover) {
            val counterpartId = counterpart(videoId)
            if (counterpartId.isNullOrBlank()) {
                noneIds += videoId
                return null
            }
            resolvedVideoId = counterpartId
            val counterpartPick = runCatching {
                streamResolver.resolveVideoPick(counterpartId, maxHeight = maxHeight)
            }.getOrNull()
            if (counterpartPick == null || counterpartPick.isStillCover ||
                counterpartPick.musicVideoType == MUSIC_VIDEO_TYPE_UGC
            ) {
                return null
            }
            pick = counterpartPick
        }

        val mp4Url = pick.url
        val uri = runCatching { Uri.parse(mp4Url) }.getOrNull()
        val videoDurationMs = pick.durationMs?.toLong()
            ?: uri?.getQueryParameter("dur")?.toDoubleOrNull()?.let { (it * 1000.0).roundToLong() }
        val expiresAtMs = pick.expiresAtMs.takeIf { it > 0L }
            ?: uri?.getQueryParameter("expire")?.toLongOrNull()?.times(1000L)
            ?: (System.currentTimeMillis() + DEFAULT_EXPIRY_MS)

        val synced = videoDurationMs != null &&
            songDurationMs != null &&
            songDurationMs > 0L &&
            abs(videoDurationMs - songDurationMs) <= SYNC_TOLERANCE_MS

        synchronized(byUrl) {
            byUrl[mp4Url] = YoutubeArtworkVideo(
                videoId = resolvedVideoId,
                userAgent = pick.userAgent,
                synced = synced,
            )
        }

        val art = AnimatedArtwork(
            key = "ytv:$videoId",
            urlSquare = mp4Url,
            urlTall = mp4Url,
            urlWide = mp4Url,
            fetchedAt = System.currentTimeMillis(),
            hasMotion = true,
        )
        synchronized(resolved) {
            resolved[videoId] = art to expiresAtMs
        }
        return art
    }

    private suspend fun counterpart(videoId: String): String? {
        val currentMap = (jsonStore.getJson<Map<String, CounterpartEntry>>(COUNTERPART_STORE_KEY) ?: emptyMap())
            .toMutableMap()
        val now = System.currentTimeMillis()
        currentMap[videoId]?.let { cached ->
            if (now - cached.at < COUNTERPART_TTL_MS) {
                return cached.v.takeIf { it.isNotEmpty() }
            }
        }

        val found = runCatching { onlineApi.videoCounterpart(videoId) }.getOrNull()
        currentMap.remove(videoId)
        currentMap[videoId] = CounterpartEntry(v = found.orEmpty(), at = now)
        if (currentMap.size > MAX_COUNTERPARTS) {
            val oldestKey = currentMap.entries.minByOrNull { it.value.at }?.key
            if (oldestKey != null) currentMap.remove(oldestKey)
        }
        jsonStore.putJson(COUNTERPART_STORE_KEY, currentMap)
        if (found.isNullOrBlank()) {
            noneIds += videoId
        }
        return found?.takeIf { it.isNotBlank() }
    }

    private fun isNetworkMetered(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        return cm?.isActiveNetworkMetered == true
    }

    companion object {
        private const val COUNTERPART_STORE_KEY = "yt_video_counterpart_v1"
        private const val MUSIC_VIDEO_TYPE_UGC = "MUSIC_VIDEO_TYPE_UGC"
        private const val COUNTERPART_TTL_MS = 30L * 24L * 3_600_000L
        private const val DEFAULT_EXPIRY_MS = 5L * 3_600_000L
        private const val SYNC_TOLERANCE_MS = 2_500L
        private const val MAX_COUNTERPARTS = 500
        private const val MAX_RESOLVED_CACHE = 32
    }
}
