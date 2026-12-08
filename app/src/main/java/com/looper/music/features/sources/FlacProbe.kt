package com.looper.music.features.sources

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

data class StreamFormat(
    val codec: String? = null,
    val kbps: Int? = null,
    val sampleRateHz: Int? = null,
    val bitDepth: Int? = null,
    val channels: Int? = null,
    val verified: Boolean = false,
) {
    val isLossless: Boolean?
        get() {
            val c = codec?.lowercase() ?: return null
            if (c.isEmpty()) return null
            return c in LOSSLESS_CODECS
        }

    val isHiRes: Boolean
        get() = isLossless == true && ((bitDepth ?: 0) >= 24 || (sampleRateHz ?: 0) > 48_000)

    companion object {
        private val LOSSLESS_CODECS = setOf(
            "flac", "alac", "wav", "aiff", "ape", "wv", "dsf", "dff", "pcm",
        )

        fun isBetter(a: StreamFormat, b: StreamFormat?): Boolean {
            if (b == null) return true
            val aLossless = a.isLossless == true
            val bLossless = b.isLossless == true
            if (aLossless != bLossless) return aLossless
            if (aLossless) {
                val depthCmp = (a.bitDepth ?: 0).compareTo(b.bitDepth ?: 0)
                if (depthCmp != 0) return depthCmp > 0
                val rateCmp = (a.sampleRateHz ?: 0).compareTo(b.sampleRateHz ?: 0)
                if (rateCmp != 0) return rateCmp > 0
                return false
            }
            return (a.kbps ?: 0) > (b.kbps ?: 0)
        }
    }
}

data class FlacInfo(
    val sampleRate: Int,
    val channels: Int,
    val bitsPerSample: Int,
    val totalSamples: Long,
)

data class ProbeResult(
    val format: StreamFormat,
    val transport: StreamTransport = StreamTransport.PROGRESSIVE,
    val seekable: Boolean = true,
    val rejected: Boolean = false,
    val encrypted: Boolean = false,
    val rejectReason: String? = null,
)

/**
 * 10-minute cached 64-byte Range probe verifying FLAC / WAV / AIFF / MP3 / Ogg / MP4 magic bytes
 * and rejecting HTML / JSON error pages and encrypted MP4 (`enca`/`encv`/`pssh`).
 */
object FlacProbe {
    private const val TTL_MS = 10L * 60_000L

    private data class CachedProbe(val result: ProbeResult, val atMs: Long)

    private val cache = ConcurrentHashMap<String, CachedProbe>()

    fun clearCache() = cache.clear()

    fun parseStreamInfo(b: ByteArray): FlacInfo? {
        if (b.size < 42) return null
        if (b[0] != 0x66.toByte() || b[1] != 0x4C.toByte() || b[2] != 0x61.toByte() || b[3] != 0x43.toByte()) {
            return null // fLaC
        }
        if ((b[4].toInt() and 0x7F) != 0) return null // first block must be STREAMINFO
        val blockSize = ((b[5].toInt() and 0xFF) shl 16) or ((b[6].toInt() and 0xFF) shl 8) or (b[7].toInt() and 0xFF)
        if (blockSize != 34) return null
        val s = 8
        val b10 = b[s + 10].toInt() and 0xFF
        val b11 = b[s + 11].toInt() and 0xFF
        val b12 = b[s + 12].toInt() and 0xFF
        val b13 = b[s + 13].toInt() and 0xFF
        val b14 = b[s + 14].toInt() and 0xFF
        val b15 = b[s + 15].toInt() and 0xFF
        val b16 = b[s + 16].toInt() and 0xFF
        val b17 = b[s + 17].toInt() and 0xFF

        val rate = (b10 shl 12) or (b11 shl 4) or (b12 ushr 4)
        val channels = ((b12 ushr 1) and 0x07) + 1
        val bits = (((b12 and 0x01) shl 4) or (b13 ushr 4)) + 1
        val samples = ((b13.toLong() and 0x0F) shl 32) or
            (b14.toLong() shl 24) or (b15.toLong() shl 16) or (b16.toLong() shl 8) or b17.toLong()
        if (rate == 0 || rate > 768_000 || bits < 4 || bits > 32) return null
        return FlacInfo(sampleRate = rate, channels = channels, bitsPerSample = bits, totalSamples = samples)
    }

    fun probeBytes(
        b: ByteArray,
        claimed: StreamFormat = StreamFormat(),
        totalBytes: Long? = null,
        seekable: Boolean = true,
    ): ProbeResult {
        if (b.isEmpty()) {
            return ProbeResult(format = claimed, seekable = seekable, rejected = true, rejectReason = "empty response")
        }

        val headText = String(b, 0, minOf(b.size, 64), Charsets.US_ASCII)
        val trimmed = headText.trimStart().lowercase()
        if (trimmed.startsWith("<!doctype") || trimmed.startsWith("<html") || trimmed.startsWith("{")) {
            return ProbeResult(
                format = claimed,
                seekable = seekable,
                rejected = true,
                rejectReason = "error page instead of audio",
            )
        }

        if (trimmed.startsWith("#extm3u")) {
            return ProbeResult(format = claimed.copy(verified = false), transport = StreamTransport.HLS, seekable = true)
        }
        if (trimmed.startsWith("<?xml") || trimmed.startsWith("<mpd")) {
            return ProbeResult(format = claimed.copy(verified = false), transport = StreamTransport.DASH, seekable = true)
        }

        val flac = parseStreamInfo(b)
        if (flac != null) {
            var kbps = claimed.kbps
            if (totalBytes != null && flac.totalSamples > 0 && flac.sampleRate > 0) {
                val sec = flac.totalSamples.toDouble() / flac.sampleRate.toDouble()
                if (sec > 0.0) kbps = ((totalBytes * 8.0) / sec / 1000.0).roundToInt()
            }
            return ProbeResult(
                format = StreamFormat(
                    codec = "flac",
                    kbps = kbps,
                    sampleRateHz = flac.sampleRate,
                    bitDepth = flac.bitsPerSample,
                    channels = flac.channels,
                    verified = true,
                ),
                seekable = seekable,
            )
        }

        // WAV: "RIFF"...."WAVE"
        if (b.size >= 12 &&
            b[0] == 0x52.toByte() && b[1] == 0x49.toByte() && b[2] == 0x46.toByte() && b[3] == 0x46.toByte() &&
            b[8] == 0x57.toByte() && b[9] == 0x41.toByte() && b[10] == 0x56.toByte() && b[11] == 0x45.toByte()
        ) {
            var channels: Int? = null
            var rate: Int? = null
            var bits: Int? = null
            if (b.size >= 36 &&
                b[12] == 0x66.toByte() && b[13] == 0x6D.toByte() && b[14] == 0x74.toByte() && b[15] == 0x20.toByte()
            ) {
                channels = (b[22].toInt() and 0xFF) or ((b[23].toInt() and 0xFF) shl 8)
                rate = (b[24].toInt() and 0xFF) or ((b[25].toInt() and 0xFF) shl 8) or
                    ((b[26].toInt() and 0xFF) shl 16) or ((b[27].toInt() and 0xFF) shl 24)
                bits = (b[34].toInt() and 0xFF) or ((b[35].toInt() and 0xFF) shl 8)
                if (rate == 0 || rate > 768_000) rate = null
                if (bits < 4 || bits > 32) bits = null
                if (channels == 0 || channels > 16) channels = null
            }
            return ProbeResult(
                format = StreamFormat(
                    codec = "wav",
                    sampleRateHz = rate ?: claimed.sampleRateHz,
                    bitDepth = bits ?: claimed.bitDepth,
                    channels = channels ?: claimed.channels,
                    kbps = claimed.kbps,
                    verified = true,
                ),
                seekable = seekable,
            )
        }

        // AIFF: "FORM"...."AIFF" or "AIFC"
        if (b.size >= 12 &&
            b[0] == 0x46.toByte() && b[1] == 0x4F.toByte() && b[2] == 0x52.toByte() && b[3] == 0x4D.toByte() &&
            b[8] == 0x41.toByte() && b[9] == 0x49.toByte() && b[10] == 0x46.toByte() &&
            (b[11] == 0x46.toByte() || b[11] == 0x43.toByte())
        ) {
            return ProbeResult(format = claimed.copy(codec = "aiff", verified = true), seekable = seekable)
        }

        // MP3: "ID3" or frame sync 0xFF 0xE0..0xFF
        if ((b.size >= 3 && b[0] == 0x49.toByte() && b[1] == 0x44.toByte() && b[2] == 0x33.toByte()) ||
            (b.size >= 2 && b[0] == 0xFF.toByte() && (b[1].toInt() and 0xE0) == 0xE0)
        ) {
            return ProbeResult(
                format = StreamFormat(
                    codec = "mp3",
                    kbps = if (claimed.isLossless == true) null else claimed.kbps,
                    sampleRateHz = claimed.sampleRateHz,
                    channels = claimed.channels,
                    verified = true,
                ),
                seekable = seekable,
            )
        }

        // Ogg: "OggS"
        if (b.size >= 4 &&
            b[0] == 0x4F.toByte() && b[1] == 0x67.toByte() && b[2] == 0x67.toByte() && b[3] == 0x53.toByte()
        ) {
            return ProbeResult(format = claimed.copy(verified = false), seekable = seekable)
        }

        // MP4 / M4A: "ftyp" at offset 4..7
        if (b.size >= 8 &&
            b[4] == 0x66.toByte() && b[5] == 0x74.toByte() && b[6] == 0x79.toByte() && b[7] == 0x70.toByte()
        ) {
            if (headText.contains("enca") || headText.contains("encv") || headText.contains("pssh")) {
                return ProbeResult(
                    format = claimed,
                    seekable = seekable,
                    rejected = true,
                    encrypted = true,
                    rejectReason = "encrypted MP4 stream",
                )
            }
            return ProbeResult(format = claimed.copy(verified = false), seekable = seekable)
        }

        return ProbeResult(format = claimed.copy(verified = false), seekable = seekable)
    }

    suspend fun probe(
        url: String,
        http: OkHttpClient,
        headers: Map<String, String> = emptyMap(),
        claimed: StreamFormat = StreamFormat(),
    ): ProbeResult = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        cache[url]?.let { hit ->
            if (now - hit.atMs < TTL_MS) return@withContext hit.result
        }

        val probeHttp = http.newBuilder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .build()

        runCatching {
            val req = Request.Builder()
                .url(url)
                .apply { headers.forEach { (k, v) -> header(k, v) } }
                .header("Range", "bytes=0-63")
                .build()
            probeHttp.newCall(req).execute().use { resp ->
                if (resp.code >= 400) {
                    return@withContext ProbeResult(
                        format = claimed,
                        rejected = true,
                        rejectReason = "HTTP ${resp.code}",
                    )
                }
                val seekable = resp.code == 206
                val contentRange = resp.header("Content-Range")
                val totalBytes = contentRange?.substringAfterLast('/')?.trim()?.toLongOrNull()
                    ?: resp.header("Content-Length")?.toLongOrNull()

                val stream = resp.body?.byteStream()
                val buf = ByteArray(64)
                var readTotal = 0
                if (stream != null) {
                    while (readTotal < 64) {
                        val n = stream.read(buf, readTotal, 64 - readTotal)
                        if (n <= 0) break
                        readTotal += n
                    }
                }
                val bytes = buf.copyOf(readTotal)
                val result = probeBytes(
                    bytes,
                    claimed = claimed,
                    totalBytes = totalBytes,
                    seekable = seekable,
                )
                if (!result.rejected) {
                    cache[url] = CachedProbe(result, now)
                }
                result
            }
        }.getOrElse { e ->
            ProbeResult(
                format = claimed,
                rejected = true,
                rejectReason = e.message ?: "probe failed",
            )
        }
    }
}
