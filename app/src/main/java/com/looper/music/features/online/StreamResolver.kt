package com.looper.music.features.online

import android.content.Context
import android.media.MediaScannerConnection
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Environment
import com.looper.music.BuildConfig
import com.looper.music.core.defaults.OnlineQuality
import com.looper.music.data.db.SongDao
import com.looper.music.data.db.SongEntity
import com.looper.music.data.settings.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import org.jaudiotagger.tag.images.ArtworkFactory
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

enum class StreamQuality {
    Low,
    Normal,
    High;

    companion object {
        fun fromOnlineQuality(q: OnlineQuality): StreamQuality = when (q) {
            OnlineQuality.Low -> Low
            OnlineQuality.Normal -> Normal
            OnlineQuality.High -> High
        }
    }
}

enum class OnlineStatus {
    Online,
    Limited,
    Offline,
}

typealias StreamPick = ResolvedStream

data class ResolvedStream(
    val videoId: String,
    val url: String,
    val mimeType: String,
    val bitrateBps: Int,
    val contentLength: Long,
    val expiresAtMs: Long,
    val clientName: String,
    val userAgent: String = InnerTubeClients.BROWSER_UA,
    val itag: Int? = null,
    val loudnessDb: Double? = null,
    val sampleRate: Int = 0,
    val channels: Int = 0,
) {
    val isValid: Boolean
        get() = System.currentTimeMillis() < expiresAtMs
}

data class VideoPick(
    val url: String,
    val userAgent: String,
    val expiresAtMs: Long,
    val width: Int,
    val height: Int,
    val durationMs: Int? = null,
    val musicVideoType: String? = null,
) {
    val isStillCover: Boolean
        get() = musicVideoType == VIDEO_TYPE_ALBUM || (width > 0 && width == height)

    val isValid: Boolean
        get() = System.currentTimeMillis() < expiresAtMs
}

class UnplayableException(reason: String) : Exception(reason)

private enum class PlayerAnswer {
    Playable,
    Refused,
    Unplayable,
    Failed,
}

private data class CachedPlayerBody(
    val body: JsonObject,
    val client: PlayerClientIdentity,
    val atMs: Long,
)

/**
 * Resolves playable audio and video stream URLs via the InnerTube `/player` cascade:
 * `VISIONOS` (up to 3 attempts w/ visitor rotation + last-byte Range validation)
 * -> `ANDROID_VR` -> `IOS`, bounded by a 20s resolve budget and an LRU-128 memory cache.
 */
@Singleton
class StreamResolver @Inject constructor(
    @ApplicationContext private val context: Context,
    private val innerTube: InnerTubeClient,
    private val http: OkHttpClient,
    private val songDao: SongDao,
    private val settingsRepository: SettingsRepository,
) {
    private val cacheMutex = Mutex()
    private val lruCache = object : LinkedHashMap<String, ResolvedStream>(MAX_CACHED + 1, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ResolvedStream>?): Boolean =
            size > MAX_CACHED
    }
    private val inflight = mutableMapOf<String, CompletableDeferred<ResolvedStream?>>()
    private val recentBodies = LinkedHashMap<String, CachedPlayerBody>(16, 0.75f, true)
    private val signedByEi = LinkedHashMap<String, String>(64, 0.75f, true)
    private val audioCacheDir: File by lazy { File(context.cacheDir, "online_audio").apply { mkdirs() } }

    @Volatile
    private var botCheckUntilMs: Long = 0L

    private val _status = MutableStateFlow(OnlineStatus.Online)
    val status: StateFlow<OnlineStatus> = _status.asStateFlow()

    val botCheckActive: Boolean
        get() = System.currentTimeMillis() < botCheckUntilMs

    private val streamHttp: OkHttpClient by lazy {
        http.newBuilder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    init {
        innerTube.onHoldChanged = { updateStatus() }
    }

    private fun updateStatus(override: OnlineStatus? = null) {
        _status.value = override ?: when {
            botCheckActive || innerTube.onHold -> OnlineStatus.Limited
            else -> OnlineStatus.Online
        }
    }

    fun isNetworkMetered(): Boolean = runCatching {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return@runCatching false
        if (cm.isActiveNetworkMetered) return@runCatching true
        val net = cm.activeNetwork ?: return@runCatching false
        val caps = cm.getNetworkCapabilities(net) ?: return@runCatching false
        !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }.getOrDefault(false)

    suspend fun currentQuality(): StreamQuality {
        val cfg = settingsRepository.settings.first()
        val chosen = if (isNetworkMetered()) cfg.onlineQualityMobile else cfg.onlineQualityWifi
        return StreamQuality.fromOnlineQuality(chosen)
    }

    /**
     * Backwards-compatible audio URL resolver returning the direct URL string.
     */
    suspend fun resolveAudioUrl(
        videoId: String,
        quality: StreamQuality? = null,
        preferMp4: Boolean = false,
    ): String? = resolve(videoId, quality = quality, preferMp4 = preferMp4)?.url

    /**
     * Resolves an audio stream for [videoId] with a 20s budget and LRU-128 caching.
     */
    suspend fun resolve(
        videoId: String,
        quality: StreamQuality? = null,
        preferMp4: Boolean = false,
        automatic: Boolean = false,
    ): ResolvedStream? = withContext(Dispatchers.IO) {
        val cfg = settingsRepository.settings.first()
        if (!BuildConfig.ENABLE_ONLINE_STREAMING || !cfg.onlineEnabled) return@withContext null

        val q = quality ?: currentQuality()
        val key = "$videoId:${q.name}:$preferMp4"

        cacheMutex.withLock {
            val hit = lruCache[key]
            if (hit != null && hit.isValid) return@withContext hit
        }

        if (automatic && (botCheckActive || innerTube.onHold)) {
            return@withContext null
        }

        val deferred: CompletableDeferred<ResolvedStream?>
        val isOwner: Boolean
        cacheMutex.withLock {
            val existing = inflight[key]
            if (existing != null) {
                deferred = existing
                isOwner = false
            } else {
                val created = CompletableDeferred<ResolvedStream?>()
                inflight[key] = created
                deferred = created
                isOwner = true
            }
        }

        if (!isOwner) {
            return@withContext runCatching {
                withTimeout(RESOLVE_BUDGET_MS) { deferred.await() }
            }.getOrNull()
        }

        try {
            val resolved = withTimeout(RESOLVE_BUDGET_MS) {
                resolveCascade(videoId, q, preferMp4)
            }
            if (resolved != null) {
                cacheMutex.withLock { lruCache[key] = resolved }
            }
            deferred.complete(resolved)
            resolved
        } catch (t: Throwable) {
            deferred.complete(null)
            null
        } finally {
            cacheMutex.withLock {
                if (inflight[key] === deferred) inflight.remove(key)
            }
        }
    }

    /**
     * Shared contract for `YoutubeVideoArtwork`: resolves a progressive `video/mp4` (`avc1`)
     * stream URL up to [maxHeight] (defaults to 720p; callers pass 480p when metered).
     */
    suspend fun resolveVideo(videoId: String, maxHeight: Int = 720): String? =
        resolveVideoPick(videoId, maxHeight = maxHeight, automatic = true)?.url

    suspend fun resolveVideoPick(
        videoId: String,
        maxHeight: Int = 720,
        automatic: Boolean = true,
    ): VideoPick? = withContext(Dispatchers.IO) {
        val cfg = settingsRepository.settings.first()
        if (!BuildConfig.ENABLE_ONLINE_STREAMING || !cfg.onlineEnabled) return@withContext null

        var cached = cacheMutex.withLock { recentBodies[videoId] }
        if (cached != null && System.currentTimeMillis() - cached.atMs > 4L * 3_600_000L) {
            cached = null
        }
        if (cached == null) {
            if (automatic && (botCheckActive || innerTube.onHold)) return@withContext null
            for (client in listOf(InnerTubeClients.visionOs, InnerTubeClients.androidVr)) {
                val vd = runCatching { innerTube.visitorData() }.getOrNull() ?: return@withContext null
                val (answer, _) = callPlayer(videoId, client, vd)
                if (answer == PlayerAnswer.Playable) break
                if (answer == PlayerAnswer.Unplayable) return@withContext null
            }
            cached = cacheMutex.withLock { recentBodies[videoId] }
            if (cached == null) return@withContext null
        }

        pickVideo(cached.body, cached.client.userAgent, maxHeight = maxHeight)
    }

    fun pickVideo(
        body: JsonObject,
        userAgent: String,
        maxHeight: Int = 720,
    ): VideoPick? {
        val sd = body["streamingData"] as? JsonObject ?: return null
        val adaptive = (sd["adaptiveFormats"] as? JsonArray).orEmpty()
            .mapNotNull { it as? JsonObject }
            .filter { f ->
                val mime = f["mimeType"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val url = f["url"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val h = f["height"]?.jsonPrimitive?.intOrNull ?: 0
                mime.startsWith("video/mp4") &&
                    mime.contains("avc1") &&
                    url.isNotEmpty() &&
                    h in 1..maxHeight
            }
            .sortedWith(
                compareBy<JsonObject> { it["height"]?.jsonPrimitive?.intOrNull ?: 0 }
                    .thenBy { it["bitrate"]?.jsonPrimitive?.intOrNull ?: 0 },
            )
        val f = adaptive.lastOrNull() ?: return null
        val url = f["url"]?.jsonPrimitive?.contentOrNull ?: return null
        val expireSecs = url.toHttpUrlOrNull()?.queryParameter("expire")?.toLongOrNull()
        val expiresAtMs = if (expireSecs == null) {
            System.currentTimeMillis() + 15 * 60_000L
        } else {
            expireSecs * 1000L - 5 * 60_000L
        }
        val details = body["videoDetails"] as? JsonObject
        val lengthSecs = details?.get("lengthSeconds")?.jsonPrimitive?.contentOrNull?.toIntOrNull()
        val approxMs = f["approxDurationMs"]?.jsonPrimitive?.contentOrNull?.toIntOrNull()
        return VideoPick(
            url = url,
            userAgent = userAgent,
            expiresAtMs = expiresAtMs,
            width = f["width"]?.jsonPrimitive?.intOrNull ?: 0,
            height = f["height"]?.jsonPrimitive?.intOrNull ?: 0,
            durationMs = approxMs ?: lengthSecs?.times(1000),
            musicVideoType = details?.get("musicVideoType")?.jsonPrimitive?.contentOrNull,
        )
    }

    suspend fun invalidate(videoId: String) {
        cacheMutex.withLock {
            val keysToRemove = lruCache.keys.filter { it.startsWith("$videoId:") }
            keysToRemove.forEach { lruCache.remove(it) }
        }
    }

    suspend fun onForbidden(videoId: String, url: String) {
        invalidate(videoId)
        val ei = url.toHttpUrlOrNull()?.queryParameter("ei")
        val signedBy = if (ei != null) cacheMutex.withLock { signedByEi[ei] } else null
        runCatching { innerTube.replaceVisitor(signedBy = signedBy) }
    }

    suspend fun reset() {
        cacheMutex.withLock {
            lruCache.clear()
            recentBodies.clear()
            signedByEi.clear()
        }
        botCheckUntilMs = 0L
        innerTube.reset()
        updateStatus()
    }

    /** Executes a bounded ranged GET using the resolved stream's bound User-Agent. */
    fun rangedGet(pick: ResolvedStream, start: Long, end: Long): Response {
        val req = Request.Builder()
            .url(pick.url)
            .header("User-Agent", pick.userAgent)
            .header("Range", "bytes=$start-$end")
            .build()
        return streamHttp.newCall(req).execute()
    }

    private suspend fun resolveCascade(
        id: String,
        q: StreamQuality,
        preferMp4: Boolean,
    ): ResolvedStream? {
        var refusals = 0

        // 1. VISIONOS: up to 3 attempts with visitor rotation + last-byte Range check.
        for (attempt in 0 until 3) {
            val vd = runCatching { innerTube.visitorData() }.getOrNull() ?: break
            val (answer, body) = callPlayer(id, InnerTubeClients.visionOs, vd)
            if (answer == PlayerAnswer.Refused) {
                refusals++
                runCatching { innerTube.replaceVisitor(signedBy = vd) }.getOrNull() ?: break
                continue
            }
            if (answer == PlayerAnswer.Unplayable) break
            if (answer != PlayerAnswer.Playable || body == null) break

            val pick = pickBestFormat(id, body, InnerTubeClients.visionOs, q, vd, preferMp4) ?: break
            if (innerTube.vetted || servesLastByte(pick)) {
                if (!innerTube.vetted) innerTube.markVetted()
                botCheckUntilMs = 0L
                updateStatus()
                return pick
            }
            runCatching { innerTube.replaceVisitor(signedBy = vd) }.getOrNull() ?: break
        }

        // 2. ANDROID_VR then IOS fallback.
        for (client in listOf(InnerTubeClients.androidVr, InnerTubeClients.ios)) {
            val vd = runCatching { innerTube.visitorData() }.getOrNull() ?: break
            val (answer, body) = callPlayer(id, client, vd)
            if (answer == PlayerAnswer.Refused) refusals++
            if (answer != PlayerAnswer.Playable || body == null) continue
            val pick = pickBestFormat(id, body, client, q, vd, preferMp4)
            if (pick != null) {
                botCheckUntilMs = 0L
                updateStatus()
                return pick
            }
        }

        if (refusals > 0) {
            botCheckUntilMs = System.currentTimeMillis() + 3L * 60_000L
            updateStatus()
        }
        return null
    }

    private suspend fun callPlayer(
        id: String,
        client: PlayerClientIdentity,
        visitorData: String,
    ): Pair<PlayerAnswer, JsonObject?> {
        return try {
            val (status, body) = innerTube.player(id, client, visitorData)
            if (status != 200 || body == null) return PlayerAnswer.Failed to null
            val ps = body["playabilityStatus"] as? JsonObject
            val st = ps?.get("status")?.jsonPrimitive?.contentOrNull ?: "OK"
            if (st == "LOGIN_REQUIRED") return PlayerAnswer.Refused to body
            if (st != "OK") {
                return if (client == InnerTubeClients.visionOs) PlayerAnswer.Unplayable to body
                else PlayerAnswer.Unplayable to body
            }
            if (body["streamingData"] !is JsonObject) return PlayerAnswer.Refused to body
            cacheMutex.withLock {
                recentBodies[id] = CachedPlayerBody(body, client, System.currentTimeMillis())
                while (recentBodies.size > 16) {
                    val firstKey = recentBodies.keys.firstOrNull() ?: break
                    recentBodies.remove(firstKey)
                }
            }
            PlayerAnswer.Playable to body
        } catch (_: Throwable) {
            PlayerAnswer.Failed to null
        }
    }

    private suspend fun pickBestFormat(
        videoId: String,
        root: JsonObject,
        client: PlayerClientIdentity,
        quality: StreamQuality,
        visitorData: String,
        preferMp4: Boolean,
    ): ResolvedStream? {
        val sd = root["streamingData"] as? JsonObject ?: return null
        val adaptive = (sd["adaptiveFormats"] as? JsonArray).orEmpty()
            .mapNotNull { it as? JsonObject }
            .filter { obj ->
                val mime = obj["mimeType"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val url = obj["url"]?.jsonPrimitive?.contentOrNull
                mime.startsWith("audio/") && !url.isNullOrBlank()
            }
        val original = adaptive.filter {
            (it["audioTrack"] as? JsonObject)?.get("audioIsDefault")?.jsonPrimitive?.booleanOrNull != false
        }
        val allAudio = original.ifEmpty { adaptive }
        val audioPool = if (preferMp4) {
            allAudio.filter {
                val m = it["mimeType"]?.jsonPrimitive?.contentOrNull.orEmpty().lowercase()
                m.contains("mp4") || m.contains("m4a") || m.contains("aac")
            }.ifEmpty { allAudio }
        } else {
            allAudio
        }

        val sorted = audioPool.sortedBy { it["bitrate"]?.jsonPrimitive?.intOrNull ?: 0 }
        val chosen = if (sorted.isNotEmpty()) {
            when (quality) {
                StreamQuality.Low -> sorted.first()
                StreamQuality.High -> sorted.last()
                StreamQuality.Normal -> sorted.minBy {
                    abs((it["bitrate"]?.jsonPrimitive?.intOrNull ?: 0) - 128_000)
                }
            }
        } else {
            (sd["formats"] as? JsonArray).orEmpty()
                .mapNotNull { it as? JsonObject }
                .filter { !it["url"]?.jsonPrimitive?.contentOrNull.isNullOrBlank() }
                .minByOrNull { it["bitrate"]?.jsonPrimitive?.intOrNull ?: Int.MAX_VALUE }
        } ?: return null

        val url = chosen["url"]?.jsonPrimitive?.contentOrNull ?: return null
        val parsed = url.toHttpUrlOrNull()
        val ei = parsed?.queryParameter("ei")
        if (ei != null) {
            cacheMutex.withLock {
                signedByEi[ei] = visitorData
                while (signedByEi.size > 512) {
                    val firstKey = signedByEi.keys.firstOrNull() ?: break
                    signedByEi.remove(firstKey)
                }
            }
        }

        val expireSecs = parsed?.queryParameter("expire")?.toLongOrNull()
        val expiresAtMs = if (expireSecs == null) {
            System.currentTimeMillis() + 15 * 60_000L
        } else {
            expireSecs * 1000L - 5 * 60_000L
        }
        val contentLen = chosen["contentLength"]?.jsonPrimitive?.contentOrNull?.toLongOrNull()
            ?: parsed?.queryParameter("clen")?.toLongOrNull()
            ?: 0L

        return ResolvedStream(
            videoId = videoId,
            url = url,
            mimeType = chosen["mimeType"]?.jsonPrimitive?.contentOrNull ?: "audio/mp4",
            bitrateBps = chosen["bitrate"]?.jsonPrimitive?.intOrNull ?: 128_000,
            contentLength = contentLen,
            expiresAtMs = expiresAtMs,
            clientName = client.name,
            userAgent = client.userAgent,
            itag = chosen["itag"]?.jsonPrimitive?.intOrNull,
            loudnessDb = chosen["loudnessDb"]?.jsonPrimitive?.doubleOrNull,
            sampleRate = chosen["audioSampleRate"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 0,
            channels = chosen["audioChannels"]?.jsonPrimitive?.intOrNull ?: 0,
        )
    }

    private fun servesLastByte(pick: ResolvedStream): Boolean {
        val len = pick.contentLength
        if (len < 2L) return true
        return try {
            val req = Request.Builder()
                .url(pick.url)
                .header("User-Agent", pick.userAgent)
                .header("Range", "bytes=${len - 1}-${len - 1}")
                .build()
            streamHttp.newCall(req).execute().use { resp -> resp.code != 403 }
        } catch (_: Exception) {
            true
        }
    }

    /**
     * Backwards-compatible helper: downloads an online track to local cache in 2 MiB ranged chunks.
     */
    suspend fun downloadToCache(
        videoId: String,
        quality: StreamQuality = StreamQuality.High,
        mp4Only: Boolean = false,
    ): File? = withContext(Dispatchers.IO) {
        val existingM4a = File(audioCacheDir, "$videoId.m4a")
        if (existingM4a.exists() && existingM4a.length() > 10_000L) return@withContext existingM4a
        if (!mp4Only) {
            val existingWebm = File(audioCacheDir, "$videoId.webm")
            if (existingWebm.exists() && existingWebm.length() > 10_000L) return@withContext existingWebm
        }

        val resolved = resolve(videoId, quality = quality, preferMp4 = mp4Only) ?: return@withContext null
        val isMp4 = resolved.mimeType.contains("mp4", true) || resolved.mimeType.contains("m4a", true)
        if (mp4Only && !isMp4) return@withContext null
        val ext = if (isMp4) "m4a" else "webm"
        val partial = File(audioCacheDir, "$videoId.$ext.partial")
        val target = File(audioCacheDir, "$videoId.$ext")

        val total = resolved.contentLength
        val chunkBytes = 2L * 1024L * 1024L
        partial.outputStream().use { out ->
            if (total > 0L) {
                var offset = 0L
                while (offset < total) {
                    val end = minOf(offset + chunkBytes - 1L, total - 1L)
                    val bytes = rangedGet(resolved, offset, end).use { resp ->
                        if (!resp.isSuccessful) return@withContext null
                        resp.body?.bytes()
                    } ?: return@withContext null
                    out.write(bytes)
                    offset = end + 1L
                }
            } else {
                val req = Request.Builder()
                    .url(resolved.url)
                    .header("User-Agent", resolved.userAgent)
                    .build()
                streamHttp.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@withContext null
                    resp.body?.byteStream()?.copyTo(out)
                }
            }
        }
        partial.renameTo(target)
        target
    }

    /**
     * Backwards-compatible helper: downloads a track as a tagged `.m4a` into `Music/Looper/`
     * and indexes it in Room.
     */
    suspend fun downloadTrackAsM4a(track: OnlineTrack): File? = withContext(Dispatchers.IO) {
        val cached = downloadToCache(track.videoId, quality = StreamQuality.High, mp4Only = true)
            ?: return@withContext null
        val tempCopy = File(context.cacheDir, "dl_${track.videoId}.m4a")
        cached.copyTo(tempCopy, overwrite = true)

        runCatching {
            val audioFile = AudioFileIO.read(tempCopy)
            val tag = audioFile.tagOrCreateAndSetDefault
            tag.setField(FieldKey.TITLE, track.title)
            tag.setField(FieldKey.ARTIST, track.artist)
            track.album?.let { tag.setField(FieldKey.ALBUM, it) }
            track.thumbnailUrl?.let { url ->
                val imgBytes = http.newCall(Request.Builder().url(url).build()).execute().use {
                    if (it.isSuccessful) it.body?.bytes() else null
                }
                if (imgBytes != null) {
                    val artTmp = File(context.cacheDir, "cover_${track.videoId}.jpg").apply { writeBytes(imgBytes) }
                    tag.deleteArtworkField()
                    tag.setField(ArtworkFactory.createArtworkFromFile(artTmp))
                    artTmp.delete()
                }
            }
            audioFile.commit()
        }

        val musicDir = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC),
            "Looper",
        ).apply { mkdirs() }
        val safeName = "${track.artist} - ${track.title}".replace(Regex("""[\\/:*?"<>|]"""), "_")
        var dest = File(musicDir, "$safeName.m4a")
        var suffix = 2
        while (dest.exists()) {
            dest = File(musicDir, "$safeName ($suffix).m4a")
            suffix++
        }
        tempCopy.copyTo(dest, overwrite = true)
        tempCopy.delete()

        songDao.insertIgnore(
            listOf(
                SongEntity(
                    path = dest.absolutePath,
                    title = track.title,
                    artist = track.artist,
                    album = track.album,
                    durationMs = track.durationSeconds * 1000L,
                    dateAdded = System.currentTimeMillis(),
                    codec = "AAC",
                    needsEnrichment = true,
                ),
            ),
        )
        MediaScannerConnection.scanFile(context, arrayOf(dest.absolutePath), null, null)
        dest
    }

    companion object {
        private const val MAX_CACHED = 128
        private const val RESOLVE_BUDGET_MS = 20_000L
    }
}
