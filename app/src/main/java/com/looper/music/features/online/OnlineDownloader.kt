package com.looper.music.features.online

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaScannerConnection
import android.os.Environment
import com.looper.music.core.defaults.OnlineQuality
import com.looper.music.core.preferences.AppJsonStore
import com.looper.music.data.db.SongDao
import com.looper.music.data.db.SongEntity
import com.looper.music.data.settings.SettingsRepository
import com.looper.music.features.sources.SourceCache
import com.looper.music.features.sources.SourceResolver
import com.looper.music.features.sources.StreamRequest
import com.looper.music.playback.lyrics.LyricsCache
import com.looper.music.playback.lyrics.LyricsFetcher
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import org.jaudiotagger.tag.images.ArtworkFactory
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs
import kotlin.math.min

enum class DownloadStatus {
    QUEUED,
    DOWNLOADING,
    COMPLETED,
    FAILED,
}

data class DownloadItem(
    val song: OnlineSong,
    val status: DownloadStatus,
    val progress: Float = 0f,
    val error: String? = null,
)

typealias Cover = CoverData
typealias DownloadsNotifier = OnlineDownloader

object DownloadFolders {
    suspend fun all(jsonStore: AppJsonStore, configuredDir: String?): Set<String> =
        OnlineDownloader.rememberedDirs(jsonStore, configuredDir)
}

object SongToOnlineSong

data class CoverData(
    val bytes: ByteArray,
    val mimeType: String,
)

/**
 * Queued online track downloader (concurrency = 2):
 * - Tries [SourceResolver.downloadStream] -> [SourceCache] first when `downloadQuality == High`,
 *   otherwise [OnlineCache.download] (`mp4Only = true`)
 * - Enriches tags via [OnlineApi.details] & [LyricsCache]
 * - Crops 16:9 `i.ytimg.com` covers to 1:1 PNG or upsizes `googleusercontent` (`=w1200-h1200-l90-rj`)
 * - Writes tags + cover via `jaudiotagger`, saves to `Music/Looper` (or user download dir),
 *   inserts into Room, and triggers `MediaScannerConnection.scanFile`.
 */
@Singleton
class OnlineDownloader @Inject constructor(
    @ApplicationContext private val context: Context,
    private val onlineApi: OnlineApi,
    private val onlineCache: OnlineCache,
    private val sourceResolver: SourceResolver,
    private val sourceCache: SourceCache,
    private val songDao: SongDao,
    private val lyricsCache: LyricsCache,
    private val settingsRepository: SettingsRepository,
    private val jsonStore: AppJsonStore,
    private val http: OkHttpClient,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val queueMutex = Mutex()
    private val pendingQueue = ArrayDeque<String>()
    private val activeJobs = mutableMapOf<String, Job>()

    private val _downloads = MutableStateFlow<Map<String, DownloadItem>>(emptyMap())
    val downloads: StateFlow<Map<String, DownloadItem>> = _downloads.asStateFlow()

    private val coverHttp: OkHttpClient by lazy {
        http.newBuilder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    suspend fun enqueue(song: OnlineSong) {
        val id = song.videoId
        queueMutex.withLock {
            val current = _downloads.value[id]
            if (current != null &&
                (current.status == DownloadStatus.QUEUED || current.status == DownloadStatus.DOWNLOADING)
            ) {
                return
            }
            _downloads.update { it + (id to DownloadItem(song = song, status = DownloadStatus.QUEUED)) }
            pendingQueue.addLast(id)
            pumpQueueLocked()
        }
    }

    suspend fun enqueue(track: OnlineTrack) = enqueue(
        OnlineSong(
            videoId = track.videoId,
            title = track.title,
            artist = track.artist,
            album = track.album,
            durationMs = track.durationSeconds * 1000,
            thumbnail = track.thumbnailUrl,
        ),
    )

    suspend fun enqueueAll(songs: List<OnlineSong>) {
        for (song in songs) enqueue(song)
    }

    suspend fun cancel(videoId: String) {
        queueMutex.withLock {
            pendingQueue.remove(videoId)
            activeJobs.remove(videoId)?.cancel()
            _downloads.update { it - videoId }
            pumpQueueLocked()
        }
    }

    suspend fun cancelAll() {
        queueMutex.withLock {
            pendingQueue.clear()
            val toCancel = _downloads.value.filterValues {
                it.status == DownloadStatus.QUEUED || it.status == DownloadStatus.DOWNLOADING
            }.keys.toList()
            for (id in toCancel) {
                activeJobs.remove(id)?.cancel()
            }
            _downloads.update { map -> map - toCancel.toSet() }
        }
    }

    fun clearFailed() {
        _downloads.update { map -> map.filterValues { it.status != DownloadStatus.FAILED } }
    }

    private fun pumpQueueLocked() {
        while (activeJobs.size < MAX_CONCURRENT && pendingQueue.isNotEmpty()) {
            val id = pendingQueue.removeFirst()
            val item = _downloads.value[id]
            if (item != null && item.status == DownloadStatus.QUEUED) {
                _downloads.update {
                    it + (id to item.copy(status = DownloadStatus.DOWNLOADING, progress = 0.1f))
                }
                activeJobs[id] = scope.launch {
                    executeDownload(item.song)
                }
            }
        }
    }

    private fun updateIfActive(id: String, transform: (DownloadItem) -> DownloadItem) {
        _downloads.update { map ->
            val current = map[id] ?: return@update map
            if (current.status != DownloadStatus.DOWNLOADING) return@update map
            map + (id to transform(current))
        }
    }

    private suspend fun executeDownload(song: OnlineSong) {
        val id = song.videoId
        var partialTemp: File? = null
        try {
            val cfg = settingsRepository.settings.first()
            val destDir = getDownloadDirectory(cfg.onlineDownloadDir)
            updateIfActive(id) { it.copy(progress = 0.15f) }

            val songRow = songDao.getByPath("yt:$id")
            val entityForMatch = songRow ?: song.toSongEntity()

            var downloadedPath: String? = null
            if (cfg.onlineDownloadQuality == OnlineQuality.High) {
                val srcStream = sourceResolver.downloadStream(entityForMatch)
                if (srcStream != null) {
                    val tier = if (srcStream.format.isLossless == true) {
                        StreamRequest.Lossless.tierKey
                    } else {
                        StreamRequest.Best.tierKey
                    }
                    downloadedPath = sourceCache.download(
                        songPath = "yt:$id",
                        tier = tier,
                        stream = srcStream,
                        onProgress = { p ->
                            updateIfActive(id) { it.copy(progress = 0.15f + p * 0.65f) }
                        },
                    )
                }
            }

            if (downloadedPath == null) {
                downloadedPath = onlineCache.download(
                    videoId = id,
                    song = entityForMatch,
                    automatic = false,
                    mp4Only = true,
                    quality = StreamQuality.fromOnlineQuality(cfg.onlineDownloadQuality),
                    onProgress = { p ->
                        updateIfActive(id) { it.copy(progress = 0.15f + p * 0.65f) }
                    },
                )
            }

            val sourceFile = downloadedPath?.let(::File)?.takeIf { it.exists() }
                ?: throw IllegalStateException(
                    onlineCache.lastError.remove(id) ?: "no M4A stream could be downloaded",
                )

            val ext = sourceFile.extension.ifBlank { "m4a" }
            val finalFile = resolveUniqueFile(
                dir = destDir,
                baseName = getTargetFileName(song.artist.orEmpty(), song.title, ext = ext),
            )
            partialTemp = File(context.cacheDir, "download_$id.$ext")
            sourceFile.copyTo(partialTemp, overwrite = true)

            updateIfActive(id) { it.copy(progress = 0.8f) }

            val details = withTimeoutOrNull(10_000L) { onlineApi.details(id) }
            val info = mergeDownloadInfo(song, details, songRow)

            var lyrics = songRow?.lyrics
            if (lyrics.isNullOrBlank() || lyrics == "__NOT_FOUND__") {
                lyrics = lyricsCache.getActive(info.artist, info.title)
                    ?.takeIf { it.isNotBlank() && it != "__NOT_FOUND__" }
            }

            val cover = downloadCover(id, info.thumbnail)
            val artPath = cover?.let { saveCover(id, it) }

            runCatching {
                val audioFile = AudioFileIO.read(partialTemp)
                val tag = audioFile.tagOrCreateAndSetDefault
                tag.setField(FieldKey.TITLE, info.title)
                info.artist?.let {
                    tag.setField(FieldKey.ARTIST, it)
                    tag.setField(FieldKey.ALBUM_ARTIST, it)
                }
                info.album?.let { tag.setField(FieldKey.ALBUM, it) }
                info.year?.let { tag.setField(FieldKey.YEAR, it.toString()) }
                if (cover != null) {
                    val coverExt = if (cover.mimeType == "image/png") "png" else "jpg"
                    val coverTmp = File(context.cacheDir, "tag_cover_$id.$coverExt")
                    coverTmp.writeBytes(cover.bytes)
                    tag.deleteArtworkField()
                    tag.setField(ArtworkFactory.createArtworkFromFile(coverTmp))
                    coverTmp.delete()
                }
                audioFile.commit()
            }

            try {
                partialTemp.copyTo(finalFile, overwrite = true)
            } catch (t: Throwable) {
                runCatching { if (finalFile.exists()) finalFile.delete() }
                throw t
            }

            val codec = when (ext.lowercase()) {
                "flac" -> "FLAC"
                "mp3" -> "MP3"
                "opus", "ogg" -> "OPUS"
                else -> "AAC"
            }
            songDao.insertIgnore(
                listOf(
                    SongEntity(
                        path = finalFile.absolutePath,
                        title = info.title,
                        artist = info.artist,
                        album = info.album,
                        year = info.year,
                        artPath = artPath,
                        lyrics = lyrics,
                        durationMs = info.durationMs?.toLong(),
                        dateAdded = System.currentTimeMillis(),
                        codec = codec,
                        needsEnrichment = true,
                    ),
                ),
            )
            rememberDownloadDir(destDir.absolutePath)
            MediaScannerConnection.scanFile(context, arrayOf(finalFile.absolutePath), null, null)

            updateIfActive(id) { it.copy(status = DownloadStatus.COMPLETED, progress = 1.0f) }
        } catch (t: Throwable) {
            _downloads.update { map ->
                val current = map[id] ?: return@update map
                map + (id to current.copy(status = DownloadStatus.FAILED, error = t.message ?: t::class.simpleName))
            }
        } finally {
            runCatching { partialTemp?.delete() }
            queueMutex.withLock {
                activeJobs.remove(id)
                pumpQueueLocked()
            }
        }
    }

    private suspend fun getDownloadDirectory(configuredDir: String?): File = withContext(Dispatchers.IO) {
        val chosen = configuredDir?.trim()?.takeIf { it.isNotEmpty() }
        if (chosen != null) {
            val custom = File(chosen)
            val created = runCatching { custom.mkdirs() || custom.exists() }.getOrDefault(false)
            if (created && custom.canWrite()) return@withContext custom
        }
        val publicDir = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC),
            "Looper",
        )
        val ok = runCatching { (publicDir.exists() || publicDir.mkdirs()) && publicDir.canWrite() }.getOrDefault(false)
        if (ok) return@withContext publicDir

        context.getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: File(context.filesDir, "Music").apply { mkdirs() }
    }

    private suspend fun rememberDownloadDir(dir: String) {
        val current = jsonStore.getJson<List<String>>(DOWNLOAD_DIRS_KEY).orEmpty().toMutableSet()
        if (current.add(dir)) {
            jsonStore.putJson(DOWNLOAD_DIRS_KEY, current.toList())
        }
    }

    private suspend fun saveCover(videoId: String, cover: CoverData): String? = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.filesDir, "album_art").apply { mkdirs() }
            val ext = if (cover.mimeType == "image/png") "png" else "jpg"
            val file = File(dir, "online_$videoId.$ext")
            file.writeBytes(cover.bytes)
            file.absolutePath
        }.getOrNull()
    }

    suspend fun downloadCover(videoId: String, thumbnail: String?): CoverData? = withContext(Dispatchers.IO) {
        for (url in coverCandidates(videoId, thumbnail)) {
            val bytes = runCatching {
                coverHttp.newCall(Request.Builder().url(url).build()).execute().use { resp ->
                    if (resp.isSuccessful) resp.body?.bytes() else null
                }
            }.getOrNull() ?: continue
            if (bytes.size < 1024) continue
            squareCover(bytes)?.let { return@withContext it }
        }
        null
    }

    private fun squareCover(bytes: ByteArray): CoverData? {
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        return try {
            val w = bmp.width
            val h = bmp.height
            if (abs(w - h) <= 2) {
                val isPng = bytes.size > 3 && bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte()
                CoverData(bytes, if (isPng) "image/png" else "image/jpeg")
            } else {
                val side = min(w, h)
                val x = (w - side) / 2
                val y = (h - side) / 2
                val cropped = Bitmap.createBitmap(bmp, x, y, side, side)
                val out = ByteArrayOutputStream()
                cropped.compress(Bitmap.CompressFormat.PNG, 100, out)
                if (cropped !== bmp) cropped.recycle()
                CoverData(out.toByteArray(), "image/png")
            }
        } finally {
            bmp.recycle()
        }
    }

    companion object {
        private const val MAX_CONCURRENT = 2
        private const val DOWNLOAD_DIRS_KEY = "online_download_dirs"
        private val GOOGLE_SIZE_REGEX = Regex("""=w\d+-h\d+[^/?#]*""")

        suspend fun rememberedDirs(jsonStore: AppJsonStore, configuredDir: String?): Set<String> {
            val saved = jsonStore.getJson<List<String>>(DOWNLOAD_DIRS_KEY).orEmpty().toMutableSet()
            if (!configuredDir.isNullOrBlank()) saved += configuredDir.trim()
            saved += File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC),
                "Looper",
            ).absolutePath
            return saved
        }

        fun sanitizeFileName(input: String): String {
            val cleaned = input.replace(Regex("""[\\/:*?"<>|]"""), "_").trim()
            return if (cleaned.isEmpty() || cleaned.replace("_", "").trim().isEmpty()) "Unknown" else cleaned
        }

        fun getTargetFileName(artist: String, title: String, ext: String = "m4a"): String {
            val cleanArtist = sanitizeFileName(artist.ifEmpty { "Unknown Artist" })
            val cleanTitle = sanitizeFileName(title.ifEmpty { "Unknown Title" })
            return "$cleanArtist - $cleanTitle.$ext"
        }

        fun resolveUniqueFile(dir: File, baseName: String): File {
            var file = File(dir, baseName)
            if (!file.exists()) return file
            val dot = baseName.lastIndexOf('.')
            val name = if (dot > 0) baseName.substring(0, dot) else baseName
            val ext = if (dot > 0) baseName.substring(dot) else ""
            var counter = 2
            while (true) {
                file = File(dir, "$name ($counter)$ext")
                if (!file.exists()) return file
                counter++
            }
        }

        fun mergeDownloadInfo(
            listed: OnlineSong,
            details: OnlineSong?,
            row: SongEntity?,
        ): OnlineSong = OnlineSong(
            videoId = listed.videoId,
            title = listed.title,
            artist = listed.artist ?: details?.artist ?: row?.artist,
            album = listed.album ?: details?.album ?: row?.album,
            durationMs = listed.durationMs ?: details?.durationMs ?: row?.durationMs?.toInt(),
            thumbnail = details?.thumbnail ?: listed.thumbnail ?: row?.artPath,
            videoType = listed.videoType ?: details?.videoType,
            year = listed.year ?: details?.year ?: row?.year,
        )

        fun coverCandidates(videoId: String, thumbnail: String?): List<String> {
            val t = thumbnail
            if (t != null && t.contains("googleusercontent.com")) {
                val big = t.replaceFirst(GOOGLE_SIZE_REGEX, "=w1200-h1200-l90-rj")
                return listOf(big, t).distinct()
            }
            return buildList {
                add("https://i.ytimg.com/vi/$videoId/maxresdefault.jpg")
                add("https://i.ytimg.com/vi/$videoId/hq720.jpg")
                if (t != null && t.startsWith("http")) add(t)
            }.distinct()
        }
    }
}
