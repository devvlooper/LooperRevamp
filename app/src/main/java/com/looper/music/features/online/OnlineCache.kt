package com.looper.music.features.online

import android.content.Context
import com.looper.music.core.defaults.OnlineQuality
import com.looper.music.data.db.SongDao
import com.looper.music.data.db.SongEntity
import com.looper.music.data.settings.SettingsRepository
import com.looper.music.playback.lyrics.LyricsFetcher
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.min

/**
 * Whole-song audio cache into `<cacheDir>/online_audio/<videoId>.{m4a,webm}` via 2 MiB
 * bounded ranged GETs and `.partial` atomic rename, single-flight coalescing, 1 retry on 403,
 * prefetch up to 3 tracks, and LRU eviction above 120% of `onlineCacheLimitMb` (default 5120 MB)
 * protecting favorites & `playCount > 2`.
 */
@Singleton
class OnlineCache @Inject constructor(
    @ApplicationContext private val context: Context,
    private val streamResolver: StreamResolver,
    private val songDao: SongDao,
    private val settingsRepository: SettingsRepository,
    private val lyricsFetcher: LyricsFetcher,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val audioCacheDir: File by lazy {
        File(context.cacheDir, "online_audio").apply { mkdirs() }
    }
    private val dirInitMutex = Mutex()
    private val downloadsMutex = Mutex()
    private val downloads = mutableMapOf<String, CompletableDeferred<String?>>()
    private val cachedIdsSet = ConcurrentHashMap.newKeySet<String>()
    val lastError = ConcurrentHashMap<String, String>()

    @Volatile
    private var initialized = false

    private suspend fun ensureDir(): File = withContext(Dispatchers.IO) {
        if (initialized) return@withContext audioCacheDir
        dirInitMutex.withLock {
            if (initialized) return@withLock
            audioCacheDir.mkdirs()
            audioCacheDir.listFiles()?.forEach { f ->
                if (f.name.endsWith(".partial")) {
                    runCatching { f.delete() }
                } else if (f.isFile) {
                    for (ext in EXTS) {
                        if (f.name.endsWith(".$ext")) {
                            cachedIdsSet += f.name.removeSuffix(".$ext")
                        }
                    }
                }
            }
            initialized = true
        }
        audioCacheDir
    }

    suspend fun cachedIds(): Set<String> {
        ensureDir()
        return cachedIdsSet.toSet()
    }

    fun isCached(videoId: String): Boolean = cachedIdsSet.contains(videoId)

    suspend fun cachedPath(videoId: String, mp4Only: Boolean = false): String? = withContext(Dispatchers.IO) {
        val dir = ensureDir()
        val extensions = if (mp4Only) listOf("m4a") else EXTS
        for (ext in extensions) {
            val f = File(dir, "$videoId.$ext")
            if (f.exists() && f.length() > 0L) {
                runCatching { f.setLastModified(System.currentTimeMillis()) }
                cachedIdsSet += videoId
                return@withContext f.absolutePath
            }
        }
        null
    }

    suspend fun isDownloading(videoId: String): Boolean = downloadsMutex.withLock {
        downloads.containsKey(videoId) || downloads.containsKey("$videoId:mp4")
    }

    /**
     * Downloads [videoId] whole using single-flight coalescing per `(videoId, mp4Only)`.
     * Returns the absolute cached file path or `null` on failure.
     */
    suspend fun download(
        videoId: String,
        song: SongEntity? = null,
        pick: ResolvedStream? = null,
        automatic: Boolean = true,
        mp4Only: Boolean = false,
        quality: StreamQuality? = null,
        onProgress: ((Float) -> Unit)? = null,
    ): String? {
        val key = if (mp4Only) "$videoId:mp4" else videoId
        val deferred: CompletableDeferred<String?>
        val isOwner: Boolean
        downloadsMutex.withLock {
            val existing = downloads[key]
            if (existing != null) {
                deferred = existing
                isOwner = false
            } else {
                val created = CompletableDeferred<String?>()
                downloads[key] = created
                deferred = created
                isOwner = true
            }
        }
        if (!isOwner) return deferred.await()

        return try {
            val path = executeDownload(
                videoId = videoId,
                song = song,
                given = pick,
                automatic = automatic,
                mp4Only = mp4Only,
                quality = quality,
                onProgress = onProgress,
            )
            deferred.complete(path)
            path
        } catch (t: Throwable) {
            lastError[videoId] = t.message ?: t::class.simpleName.orEmpty()
            deferred.complete(null)
            null
        } finally {
            downloadsMutex.withLock {
                if (downloads[key] === deferred) downloads.remove(key)
            }
        }
    }

    private fun isMp4Stream(pick: ResolvedStream): Boolean {
        val m = pick.mimeType.lowercase()
        return !m.contains("webm") && (m.contains("mp4") || m.contains("m4a") || m.contains("aac"))
    }

    private suspend fun executeDownload(
        videoId: String,
        song: SongEntity?,
        given: ResolvedStream?,
        automatic: Boolean,
        mp4Only: Boolean,
        quality: StreamQuality?,
        onProgress: ((Float) -> Unit)?,
    ): String? = withContext(Dispatchers.IO) {
        cachedPath(videoId, mp4Only = mp4Only)?.let { existing ->
            fetchLyricsAsync(videoId, song)
            return@withContext existing
        }

        val dir = ensureDir()
        val partial = File(dir, "$videoId.${if (mp4Only) "mp4" else "any"}.partial")

        suspend fun resolveFresh(): ResolvedStream =
            streamResolver.resolve(
                videoId = videoId,
                quality = quality,
                preferMp4 = mp4Only,
                automatic = automatic,
            ) ?: throw StreamUnavailableException("No playable stream for $videoId")

        var out: FileOutputStream? = null
        try {
            var currentPick = given ?: resolveFresh()
            if (mp4Only && !isMp4Stream(currentPick)) {
                throw IllegalStateException("No M4A stream for $videoId")
            }

            out = FileOutputStream(partial, false)
            var pos = 0L
            var total: Long? = currentPick.contentLength.takeIf { it > 0L }
            var retried403 = false

            while (total == null || pos < total) {
                val cfg = settingsRepository.settings.first()
                if (!cfg.onlineEnabled) throw StreamUnavailableException("online music is turned off")

                val end = if (total == null) pos + CHUNK_BYTES - 1L else min(pos + CHUNK_BYTES, total) - 1L
                val resp = streamResolver.rangedGet(currentPick, pos, end)
                val code = resp.code

                if (code == 403 && !retried403) {
                    resp.close()
                    retried403 = true
                    streamResolver.onForbidden(videoId, currentPick.url)
                    val next = resolveFresh()
                    if (mp4Only && !isMp4Stream(next)) {
                        throw IllegalStateException("No M4A stream for $videoId")
                    }
                    if (next.itag != currentPick.itag || next.mimeType != currentPick.mimeType) {
                        out?.close()
                        out = FileOutputStream(partial, false)
                        pos = 0L
                        total = next.contentLength.takeIf { it > 0L }
                    }
                    currentPick = next
                    continue
                }

                if (code != 206 && code != 200) {
                    resp.close()
                    throw IOException("HTTP $code")
                }
                if (code == 200 && pos > 0L) {
                    resp.close()
                    throw IOException("Server ignored byte range")
                }

                val crTotal = resp.header("Content-Range")
                    ?.substringAfterLast('/')
                    ?.trim()
                    ?.toLongOrNull()
                if (total == null && crTotal != null) {
                    total = crTotal
                }

                var got = 0L
                resp.use { r ->
                    val bodyStream = r.body?.byteStream() ?: throw IOException("Empty response body")
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val read = bodyStream.read(buf)
                        if (read <= 0) break
                        out!!.write(buf, 0, read)
                        got += read
                    }
                }
                if (got == 0L) break
                pos += got
                val t = total
                if (t != null && t > 0L) {
                    onProgress?.invoke((pos.toFloat() / t.toFloat()).coerceIn(0f, 1f))
                }
                if (t == null) break
            }

            out?.flush()
            out?.close()
            out = null

            val expected = total
            if (expected != null && pos < expected) {
                throw IOException("Incomplete download: $pos of $expected")
            }

            val ext = if (currentPick.mimeType.contains("webm", ignoreCase = true)) "webm" else "m4a"
            val target = File(dir, "$videoId.$ext")
            if (!partial.renameTo(target)) {
                partial.copyTo(target, overwrite = true)
                partial.delete()
            }
            cachedIdsSet += videoId
            lastError.remove(videoId)
            fetchLyricsAsync(videoId, song)
            scope.launch { evict() }
            target.absolutePath
        } catch (t: Throwable) {
            runCatching { out?.close() }
            runCatching { partial.delete() }
            lastError[videoId] = t.message ?: t::class.simpleName.orEmpty()
            null
        }
    }

    private fun fetchLyricsAsync(videoId: String, song: SongEntity?) {
        scope.launch {
            runCatching {
                val target = song ?: songDao.getByPath("yt:$videoId") ?: return@runCatching
                if (target.lyrics.isNullOrBlank()) {
                    val fetched = lyricsFetcher.fetchLyrics(
                        title = target.title,
                        artist = target.artist,
                        album = target.album,
                        durationSeconds = ((target.durationMs ?: 0L) / 1000L).toInt(),
                        filePath = target.path,
                    )
                    if (fetched?.lrc != null && target.id > 0L) {
                        songDao.updateLyrics(target.id, fetched.lrc, target.lyricsOffsetMs)
                    }
                }
            }
        }
    }

    /** Preloads up to the next 3 upcoming online tracks one at a time. */
    suspend fun prefetch(upcoming: Iterable<SongEntity>) {
        val cfg = settingsRepository.settings.first()
        if (!cfg.onlineEnabled || !cfg.onlinePreload) return
        if (!cfg.onlinePreloadOnMobile && streamResolver.isNetworkMetered()) return
        val ids = upcoming.mapNotNull { it.videoId }.distinct().take(MAX_PREFETCH_TRACKS)
        for (id in ids) {
            download(id, automatic = true)
        }
    }

    suspend fun sizeBytes(): Long = withContext(Dispatchers.IO) {
        ensureDir().listFiles()
            ?.filter { it.isFile && !it.name.endsWith(".partial") }
            ?.sumOf { it.length() }
            ?: 0L
    }

    suspend fun clear() = withContext(Dispatchers.IO) {
        val dir = ensureDir()
        val activeKeys = downloadsMutex.withLock {
            downloads.keys.map { it.substringBefore(':') }.toSet()
        }
        dir.listFiles()?.forEach { f ->
            val id = f.name.substringBefore('.')
            if (id !in activeKeys) {
                runCatching {
                    if (f.delete()) cachedIdsSet.remove(id)
                }
            }
        }
    }

    /**
     * Evicts LRU files exceeding `onlineCacheLimitMb` (default 5120 MB).
     * Pass 1 protects favorites and songs with `playCount > 2`.
     * Pass 2 evicts protected files only when exceeding 120% of limit.
     */
    suspend fun evict() = withContext(Dispatchers.IO) {
        val cfg = settingsRepository.settings.first()
        val limitBytes = cfg.onlineCacheLimitMb.toLong().coerceAtLeast(100L) * 1024L * 1024L
        val dir = ensureDir()
        val files = dir.listFiles()
            ?.filter { it.isFile && !it.name.endsWith(".partial") }
            ?.map { f -> Triple(f, f.length(), f.lastModified()) }
            ?.sortedBy { it.third }
            ?: return@withContext

        var total = files.sumOf { it.second }
        if (total <= limitBytes) return@withContext

        val protectedIds = runCatching {
            songDao.getAllSongs()
                .filter { it.isOnline && (it.isFavorite || it.playCount > 2) }
                .mapNotNull { it.videoId }
                .toSet()
        }.getOrDefault(emptySet())

        val deleted = mutableSetOf<String>()
        // Pass 1: evict unprotected files oldest-first until total <= limitBytes.
        for ((file, size, _) in files) {
            if (total <= limitBytes) break
            val id = file.name.substringBefore('.')
            if (id in protectedIds) continue
            if (runCatching { file.delete() }.getOrDefault(false)) {
                deleted += id
                cachedIdsSet.remove(id)
                total -= size
            }
        }

        // Pass 2: if still above 120% hard cap, evict protected files until <= 120%.
        val hardLimit = (limitBytes.toDouble() * 1.2).toLong()
        if (total > hardLimit) {
            for ((file, size, _) in files) {
                if (total <= hardLimit) break
                val id = file.name.substringBefore('.')
                if (id in deleted) continue
                if (runCatching { file.delete() }.getOrDefault(false)) {
                    deleted += id
                    cachedIdsSet.remove(id)
                    total -= size
                }
            }
        }
    }

    suspend fun download(
        videoId: String,
        quality: OnlineQuality,
        mp4Only: Boolean = false,
    ): String? = download(
        videoId = videoId,
        mp4Only = mp4Only,
        quality = StreamQuality.fromOnlineQuality(quality),
    )

    companion object {
        private const val CHUNK_BYTES = 2L * 1024L * 1024L
        private const val MAX_PREFETCH_TRACKS = 3
        private val EXTS = listOf("m4a", "webm")
    }
}
