package com.looper.music.features.sources

import android.content.Context
import com.looper.music.data.settings.SettingsRepository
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
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Whole-song audio cache (`<cacheDir>/source_audio`, default `2048 MB` LRU) for external
 * music sources and substituted YouTube tracks.
 */
@Singleton
class SourceCache @Inject constructor(
    @ApplicationContext private val context: Context,
    private val http: OkHttpClient,
    private val settingsRepository: SettingsRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val cacheDir: File by lazy { File(context.cacheDir, "source_audio").apply { mkdirs() } }
    private val initMutex = Mutex()
    private val downloadsMutex = Mutex()
    private val downloads = mutableMapOf<String, CompletableDeferred<String?>>()

    @Volatile
    private var initialized = false

    private val cacheHttp: OkHttpClient by lazy {
        http.newBuilder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    private suspend fun ensureDir(): File = withContext(Dispatchers.IO) {
        if (initialized) return@withContext cacheDir
        initMutex.withLock {
            if (initialized) return@withLock
            cacheDir.mkdirs()
            cacheDir.listFiles()?.forEach { f ->
                if (f.name.endsWith(".partial")) runCatching { f.delete() }
            }
            initialized = true
        }
        cacheDir
    }

    suspend fun cachedPath(
        songPath: String,
        tier: String,
        allowLowerTier: Boolean = false,
    ): String? = withContext(Dispatchers.IO) {
        val dir = ensureDir()
        val tiers = if (allowLowerTier && tier == "lossless") {
            listOf("lossless", "high", "low")
        } else {
            listOf(tier)
        }
        for (t in tiers) {
            val key = keyFor(songPath, t)
            for (ext in EXTS) {
                val f = File(dir, "$key.$ext")
                if (f.exists() && f.length() > 0L) {
                    runCatching { f.setLastModified(System.currentTimeMillis()) }
                    return@withContext f.absolutePath
                }
            }
        }
        null
    }

    suspend fun isDownloading(songPath: String, tier: String): Boolean = downloadsMutex.withLock {
        downloads.containsKey(keyFor(songPath, tier))
    }

    suspend fun download(
        songPath: String,
        tier: String,
        stream: SourceStream,
        onProgress: ((Float) -> Unit)? = null,
    ): String? {
        val key = keyFor(songPath, tier)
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
            val path = executeDownload(key, songPath, tier, stream, onProgress)
            deferred.complete(path)
            path
        } catch (_: Throwable) {
            deferred.complete(null)
            null
        } finally {
            downloadsMutex.withLock {
                if (downloads[key] === deferred) downloads.remove(key)
            }
        }
    }

    private suspend fun executeDownload(
        key: String,
        songPath: String,
        tier: String,
        stream: SourceStream,
        onProgress: ((Float) -> Unit)?,
    ): String? = withContext(Dispatchers.IO) {
        if (stream.transport != StreamTransport.PROGRESSIVE) return@withContext null
        cachedPath(songPath, tier)?.let { return@withContext it }

        val dir = ensureDir()
        val partial = File(dir, "$key.partial")
        var out: FileOutputStream? = null
        try {
            out = FileOutputStream(partial, false)
            var pos = 0L
            var total: Long? = null

            while (total == null || pos < total) {
                val req = Request.Builder()
                    .url(stream.url)
                    .apply {
                        stream.headers.forEach { (k, v) -> header(k, v) }
                        if (stream.userAgent != null) header("User-Agent", stream.userAgent)
                        if (stream.seekable) header("Range", "bytes=$pos-")
                    }
                    .build()

                val resp = cacheHttp.newCall(req).execute()
                val code = resp.code
                if (code != 206 && code != 200) {
                    resp.close()
                    throw IOException("HTTP $code")
                }
                if (code == 200 && pos > 0L) {
                    resp.close()
                    throw IOException("Server ignored byte range")
                }

                val cr = resp.header("Content-Range")
                if (cr != null) {
                    if (total == null) total = cr.substringAfterLast('/').trim().toLongOrNull()
                } else if (code == 200 && total == null) {
                    total = resp.header("Content-Length")?.toLongOrNull()
                }

                var got = 0L
                resp.use { r ->
                    val bodyStream = r.body?.byteStream() ?: throw IOException("Empty response body")
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val read = bodyStream.read(buf)
                        if (read <= 0) break
                        out.write(buf, 0, read)
                        got += read
                    }
                }
                if (got == 0L) break
                pos += got
                val t = total
                if (t != null && t > 0L) {
                    onProgress?.invoke((pos.toFloat() / t.toFloat()).coerceIn(0f, 1f))
                }
                if (code == 200 || t == null) break
            }

            out.flush()
            out.close()
            out = null

            val expected = total
            if (expected != null && pos < expected) {
                throw IOException("Incomplete download: $pos of $expected")
            }

            val ext = extensionFor(stream)
            val target = File(dir, "$key.$ext")
            if (!partial.renameTo(target)) {
                partial.copyTo(target, overwrite = true)
                partial.delete()
            }
            scope.launch { evict() }
            target.absolutePath
        } catch (_: Throwable) {
            runCatching { out?.close() }
            runCatching { partial.delete() }
            null
        }
    }

    private fun extensionFor(stream: SourceStream): String {
        val c = stream.format.codec?.lowercase() ?: stream.codec?.lowercase()
        if (c == "alac" || c == "aac") return "m4a"
        if (c == "vorbis") return "ogg"
        if (c != null && c in EXTS) return c
        val urlPath = stream.url.toHttpUrlOrNull()?.encodedPath?.lowercase().orEmpty()
        for (ext in EXTS) {
            if (urlPath.endsWith(".$ext")) return ext
        }
        return "flac"
    }

    suspend fun sizeBytes(): Long = withContext(Dispatchers.IO) {
        ensureDir().listFiles()
            ?.filter { it.isFile && !it.name.endsWith(".partial") }
            ?.sumOf { it.length() }
            ?: 0L
    }

    suspend fun clear() = withContext(Dispatchers.IO) {
        val dir = ensureDir()
        val active = downloadsMutex.withLock { downloads.keys.toSet() }
        dir.listFiles()?.forEach { f ->
            val key = f.name.substringBefore('.')
            if (key !in active) runCatching { f.delete() }
        }
    }

    suspend fun evict() = withContext(Dispatchers.IO) {
        val limitMb = settingsRepository.settings.first().sourceCacheLimitMb.coerceAtLeast(100)
        val limitBytes = limitMb.toLong() * 1024L * 1024L
        val dir = ensureDir()
        val files = dir.listFiles()
            ?.filter { it.isFile && !it.name.endsWith(".partial") }
            ?.map { Triple(it, it.length(), it.lastModified()) }
            ?.sortedBy { it.third }
            ?: return@withContext

        var total = files.sumOf { it.second }
        if (total <= limitBytes) return@withContext
        for ((f, size, _) in files) {
            if (total <= limitBytes) break
            if (runCatching { f.delete() }.getOrDefault(false)) {
                total -= size
            }
        }
    }

    companion object {
        const val DEFAULT_LIMIT_MB = 2048
        private val EXTS = listOf("flac", "m4a", "wav", "aiff", "mp3", "ogg", "opus", "aac")

        fun keyFor(songPath: String, tier: String): String {
            val digest = MessageDigest.getInstance("SHA-1")
                .digest("$songPath|$tier".toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }
    }
}
