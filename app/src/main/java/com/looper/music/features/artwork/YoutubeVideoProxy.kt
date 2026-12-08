package com.looper.music.features.artwork

import android.net.Uri
import com.looper.music.features.online.InnerTubeClients
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Local loopback proxy (`127.0.0.1` on an ephemeral port via `ServerSocket(0)`)
 * that converts ExoPlayer's open-ended `Range: bytes=0-` or whole-file requests
 * into bounded 2 MiB `googlevideo` GETs (preventing 403s on open-ended ranges).
 */
@Singleton
class YoutubeVideoProxy @Inject constructor(
    private val http: OkHttpClient,
) {
    private data class ProxyTarget(
        val url: String,
        val userAgent: String,
        @Volatile var cachedTotalBytes: Long? = null,
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val serverMutex = Mutex()
    private val targets = object : LinkedHashMap<String, ProxyTarget>(MAX_TARGETS, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ProxyTarget>?): Boolean =
            size > MAX_TARGETS
    }

    @Volatile private var serverSocket: ServerSocket? = null
    @Volatile private var boundPort: Int = -1

    suspend fun urlFor(
        url: String,
        userAgent: String = InnerTubeClients.visionOs.userAgent,
    ): String {
        val port = ensureStarted()
        val key = (url.hashCode().toLong() and 0xFFFF_FFFFL).toString()
        synchronized(targets) {
            targets[key] = ProxyTarget(url = url, userAgent = userAgent)
        }
        return "http://127.0.0.1:$port/v/$key.mp4"
    }

    private suspend fun ensureStarted(): Int = withContext(Dispatchers.IO) {
        val existing = serverSocket
        if (existing != null && !existing.isClosed && boundPort > 0) {
            return@withContext boundPort
        }
        serverMutex.withLock {
            val current = serverSocket
            if (current != null && !current.isClosed && boundPort > 0) {
                return@withLock boundPort
            }
            val socket = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
            serverSocket = socket
            boundPort = socket.localPort
            scope.launch { acceptLoop(socket) }
            boundPort
        }
    }

    private fun acceptLoop(server: ServerSocket) {
        while (scope.isActive && !server.isClosed) {
            val client = runCatching { server.accept() }.getOrNull() ?: break
            scope.launch {
                client.use { serve(it) }
            }
        }
    }

    private fun serve(socket: Socket) {
        runCatching {
            socket.soTimeout = 30_000
            val input = BufferedInputStream(socket.getInputStream())
            val out = BufferedOutputStream(socket.getOutputStream())

            val requestLine = readHttpLine(input) ?: return
            val parts = requestLine.split(' ')
            if (parts.size < 2) return
            val method = parts[0].uppercase()
            val rawPath = parts[1].substringBefore('?')

            val headers = mutableMapOf<String, String>()
            while (true) {
                val line = readHttpLine(input) ?: break
                if (line.isEmpty()) break
                val colon = line.indexOf(':')
                if (colon > 0) {
                    val name = line.substring(0, colon).trim().lowercase()
                    val value = line.substring(colon + 1).trim()
                    headers[name] = value
                }
            }

            val fileName = rawPath.substringAfterLast('/')
            val key = fileName.removeSuffix(".mp4")
            val target = synchronized(targets) { targets[key] }
            if (target == null) {
                writeSimpleResponse(out, 404, "Not Found")
                return
            }

            val total = resolveTotalLength(target)
            if (total == null || total <= 0L) {
                writeSimpleResponse(out, 404, "Not Found")
                return
            }

            val rangeHeader = headers["range"]
            val range = parseRange(rangeHeader, total)
            if (range == null) {
                val headerText = buildString {
                    append("HTTP/1.1 416 Range Not Satisfiable\r\n")
                    append("Content-Range: bytes */").append(total).append("\r\n")
                    append("Connection: close\r\n\r\n")
                }
                out.write(headerText.toByteArray(Charsets.US_ASCII))
                out.flush()
                return
            }

            val (start, end) = range
            val contentLength = end - start + 1L
            val isPartial = rangeHeader != null
            val responseHeaders = buildString {
                if (isPartial) {
                    append("HTTP/1.1 206 Partial Content\r\n")
                    append("Content-Range: bytes ").append(start).append('-').append(end).append('/').append(total).append("\r\n")
                } else {
                    append("HTTP/1.1 200 OK\r\n")
                }
                append("Content-Type: video/mp4\r\n")
                append("Accept-Ranges: bytes\r\n")
                append("Content-Length: ").append(contentLength).append("\r\n")
                append("Connection: close\r\n\r\n")
            }
            out.write(responseHeaders.toByteArray(Charsets.US_ASCII))
            out.flush()

            if (method == "HEAD") return

            val upstreamClient = http.newBuilder()
                .callTimeout(30_000L, TimeUnit.MILLISECONDS)
                .readTimeout(20_000L, TimeUnit.MILLISECONDS)
                .build()

            val buffer = ByteArray(16 * 1024)
            var pos = start
            while (pos <= end) {
                val last = minOf(pos + CHUNK_SIZE_BYTES - 1L, end)
                val req = Request.Builder()
                    .url(target.url)
                    .header("User-Agent", target.userAgent)
                    .header("Range", "bytes=$pos-$last")
                    .build()
                var ok = false
                upstreamClient.newCall(req).execute().use { resp ->
                    if (resp.code == 206 || resp.code == 200) {
                        val stream = resp.body?.byteStream()
                        if (stream != null) {
                            var copied = 0L
                            val expected = last - pos + 1L
                            while (copied < expected) {
                                val toRead = minOf(buffer.size.toLong(), expected - copied).toInt()
                                val n = stream.read(buffer, 0, toRead)
                                if (n <= 0) break
                                out.write(buffer, 0, n)
                                copied += n
                            }
                            out.flush()
                            ok = copied > 0L
                        }
                    }
                }
                if (!ok) break
                pos = last + 1L
            }
            out.flush()
        }
    }

    private fun resolveTotalLength(target: ProxyTarget): Long? {
        target.cachedTotalBytes?.let { return it }
        val clen = runCatching {
            Uri.parse(target.url).getQueryParameter("clen")?.toLongOrNull()
        }.getOrNull()
        if (clen != null && clen > 0L) {
            target.cachedTotalBytes = clen
            return clen
        }

        // Fallback 1-byte range probe if URL omits `clen`
        val probed = runCatching {
            val req = Request.Builder()
                .url(target.url)
                .header("User-Agent", target.userAgent)
                .header("Range", "bytes=0-0")
                .build()
            http.newCall(req).execute().use { resp ->
                val cr = resp.header("Content-Range")
                val totalFromCr = cr?.substringAfter('/')?.toLongOrNull()
                totalFromCr ?: resp.header("Content-Length")?.toLongOrNull()
            }
        }.getOrNull()
        if (probed != null && probed > 0L) {
            target.cachedTotalBytes = probed
        }
        return probed
    }

    private fun writeSimpleResponse(out: BufferedOutputStream, code: Int, reason: String) {
        val text = "HTTP/1.1 $code $reason\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
        out.write(text.toByteArray(Charsets.US_ASCII))
        out.flush()
    }

    private fun readHttpLine(input: InputStream): String? {
        val baos = ByteArrayOutputStream(128)
        var b = input.read()
        if (b == -1) return null
        while (b != -1) {
            if (b == '\n'.code) break
            if (b != '\r'.code) baos.write(b)
            b = input.read()
        }
        return baos.toString(Charsets.US_ASCII.name())
    }

    fun stop() {
        runCatching { serverSocket?.close() }
        serverSocket = null
        boundPort = -1
    }

    companion object {
        const val CHUNK_SIZE_BYTES = 2L * 1024L * 1024L // 2 MiB
        private const val MAX_TARGETS = 16
        private val RANGE_REGEX = Regex("""^bytes=(\d*)-(\d*)$""")

        /**
         * Parses an HTTP `Range` header into an inclusive `(start, end)` byte span
         * clamped to `total`, returning `0..(total - 1)` when `header == null`,
         * or `null` when unsatisfiable.
         */
        fun parseRange(header: String?, total: Long): Pair<Long, Long>? {
            if (total <= 0L) return null
            if (header == null) return 0L to (total - 1L)
            val m = RANGE_REGEX.matchEntire(header.trim()) ?: return null
            val a = m.groupValues[1]
            val b = m.groupValues[2]
            if (a.isEmpty()) {
                val suffix = b.toLongOrNull() ?: return null
                if (suffix <= 0L) return null
                val start = (total - suffix).coerceAtLeast(0L)
                return start to (total - 1L)
            }
            val start = a.toLongOrNull() ?: return null
            val end = if (b.isEmpty()) total - 1L else (b.toLongOrNull() ?: return null)
            if (start >= total || end < start) return null
            return start to minOf(end, total - 1L)
        }
    }
}
