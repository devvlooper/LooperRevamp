package com.looper.music.playback.analyze

import java.io.File
import java.io.RandomAccessFile
import kotlin.math.pow
import kotlin.math.roundToInt

data class AudioTechnicalInfo(
    val codec: String,
    val sampleRateHz: Int,
    val channels: Int,
    val bitsPerSample: Int,
    val bitrateKbps: Int,
    val isLossless: Boolean,
    val durationMs: Long,
)

/**
 * Inspects local audio file headers (FLAC STREAMINFO, WAV/RF64 fmt, MP4/M4A/ALAC,
 * AIFF COMM, DSF/DFF) within a 1 MB header window.
 */
object AudioHeaderAnalyzer {
    fun inspect(file: File, fallbackDurationMs: Long = 0L, fallbackBitrateKbps: Int = 0): AudioTechnicalInfo? {
        if (!file.exists() || !file.canRead()) return null
        val size = file.length()
        if (size < 16L) return null
        val windowSize = minOf(size, 1024L * 1024L).toInt()
        val buf = ByteArray(windowSize)
        RandomAccessFile(file, "r").use { raf -> raf.readFully(buf) }

        val ext = file.extension.uppercase()
        return when {
            startsWith(buf, "fLaC") -> parseFlac(buf, size, fallbackDurationMs)
            startsWith(buf, "RIFF") || startsWith(buf, "RF64") -> parseWav(buf, size, fallbackDurationMs)
            startsWith(buf, "FORM") -> parseAiff(buf, size)
            startsWith(buf, "DSD ") -> parseDsf(buf)
            ext in setOf("M4A", "MP4", "ALAC") -> parseMp4(buf, size, fallbackDurationMs, fallbackBitrateKbps)
            else -> {
                val isLossless = ext in setOf("FLAC", "WAV", "AIFF", "AIF", "ALAC", "WV", "APE", "DSF", "DFF")
                val br = if (fallbackBitrateKbps > 0) fallbackBitrateKbps
                else if (fallbackDurationMs > 0) ((size * 8.0) / (fallbackDurationMs / 1000.0) / 1000.0).roundToInt()
                else 0
                AudioTechnicalInfo(
                    codec = if (ext == "WEBM") "OPUS" else ext,
                    sampleRateHz = 44100,
                    channels = 2,
                    bitsPerSample = if (isLossless) 16 else 0,
                    bitrateKbps = br,
                    isLossless = isLossless,
                    durationMs = fallbackDurationMs,
                )
            }
        }
    }

    private fun parseFlac(buf: ByteArray, fileSize: Long, fallbackDurMs: Long): AudioTechnicalInfo? {
        if (buf.size < 42) return null
        val sampleRate = ((buf[18].toInt() and 0xFF) shl 12) or
            ((buf[19].toInt() and 0xFF) shl 4) or
            ((buf[20].toInt() and 0xF0) ushr 4)
        val channels = ((buf[20].toInt() and 0x0E) ushr 1) + 1
        val bps = (((buf[20].toInt() and 0x01) shl 4) or ((buf[21].toInt() and 0xF0) ushr 4)) + 1
        val totalSamples = ((buf[21].toLong() and 0x0F) shl 32) or
            ((buf[22].toLong() and 0xFF) shl 24) or
            ((buf[23].toLong() and 0xFF) shl 16) or
            ((buf[24].toLong() and 0xFF) shl 8) or
            (buf[25].toLong() and 0xFF)
        val durMs = if (sampleRate > 0 && totalSamples > 0) (totalSamples * 1000L) / sampleRate else fallbackDurMs
        val br = if (durMs > 0) ((fileSize * 8.0) / (durMs / 1000.0) / 1000.0).roundToInt() else 0
        return AudioTechnicalInfo("FLAC", sampleRate, channels, bps, br, true, durMs)
    }

    private fun parseWav(buf: ByteArray, fileSize: Long, fallbackDurMs: Long): AudioTechnicalInfo? {
        val fmtIdx = findAscii(buf, "fmt ") ?: return null
        if (fmtIdx + 24 >= buf.size) return null
        val channels = u16Le(buf, fmtIdx + 10)
        val sampleRate = u32Le(buf, fmtIdx + 12).toInt()
        val byteRate = u32Le(buf, fmtIdx + 16)
        val bits = u16Le(buf, fmtIdx + 22)
        val durMs = if (byteRate > 0) (fileSize * 1000L) / byteRate else fallbackDurMs
        val br = if (byteRate > 0) (byteRate * 8 / 1000).toInt() else 0
        return AudioTechnicalInfo("WAV", sampleRate, channels, bits, br, true, durMs)
    }

    private fun parseAiff(buf: ByteArray, fileSize: Long): AudioTechnicalInfo? {
        val commIdx = findAscii(buf, "COMM") ?: return null
        if (commIdx + 26 >= buf.size) return null
        val channels = u16Be(buf, commIdx + 8)
        val numFrames = u32Be(buf, commIdx + 10)
        val bits = u16Be(buf, commIdx + 14)
        val sampleRate = parseExtended80Be(buf, commIdx + 16).roundToInt()
        val durMs = if (sampleRate > 0) (numFrames * 1000L) / sampleRate else 0L
        val br = if (durMs > 0) ((fileSize * 8.0) / (durMs / 1000.0) / 1000.0).roundToInt() else 0
        return AudioTechnicalInfo("AIFF", sampleRate, channels, bits, br, true, durMs)
    }

    private fun parseDsf(buf: ByteArray): AudioTechnicalInfo? {
        val fmtIdx = findAscii(buf, "fmt ") ?: return null
        if (fmtIdx + 36 >= buf.size) return null
        val channels = u32Le(buf, fmtIdx + 20).toInt()
        val sampleRate = u32Le(buf, fmtIdx + 28).toInt()
        val bits = u32Le(buf, fmtIdx + 32).toInt()
        val br = (sampleRate.toLong() * channels * bits / 1000L).toInt()
        return AudioTechnicalInfo("DSF", sampleRate, channels, bits, br, true, 0L)
    }

    private fun parseMp4(buf: ByteArray, fileSize: Long, fallbackDurMs: Long, fallbackBr: Int): AudioTechnicalInfo {
        val hasAlac = findAscii(buf, "alac") != null
        val hasFlac = findAscii(buf, "fLaC") != null
        val hasOpus = findAscii(buf, "Opus") != null
        val codec = when {
            hasAlac -> "ALAC"
            hasFlac -> "FLAC"
            hasOpus -> "OPUS"
            else -> "AAC"
        }
        val lossless = codec == "ALAC" || codec == "FLAC"
        val br = if (fallbackBr > 0) fallbackBr
        else if (fallbackDurMs > 0) ((fileSize * 8.0) / (fallbackDurMs / 1000.0) / 1000.0).roundToInt()
        else 0
        return AudioTechnicalInfo(codec, 44100, 2, if (lossless) 16 else 0, br, lossless, fallbackDurMs)
    }

    private fun startsWith(buf: ByteArray, ascii: String): Boolean {
        if (buf.size < ascii.length) return false
        for (i in ascii.indices) {
            if (buf[i].toInt().toChar() != ascii[i]) return false
        }
        return true
    }

    private fun findAscii(buf: ByteArray, needle: String): Int? {
        val b = needle.toByteArray(Charsets.US_ASCII)
        outer@ for (i in 0..(buf.size - b.size)) {
            for (j in b.indices) if (buf[i + j] != b[j]) continue@outer
            return i
        }
        return null
    }

    private fun u16Le(b: ByteArray, off: Int): Int =
        (b[off].toInt() and 0xFF) or ((b[off + 1].toInt() and 0xFF) shl 8)

    private fun u32Le(b: ByteArray, off: Int): Long =
        (b[off].toLong() and 0xFF) or
            ((b[off + 1].toLong() and 0xFF) shl 8) or
            ((b[off + 2].toLong() and 0xFF) shl 16) or
            ((b[off + 3].toLong() and 0xFF) shl 24)

    private fun u16Be(b: ByteArray, off: Int): Int =
        ((b[off].toInt() and 0xFF) shl 8) or (b[off + 1].toInt() and 0xFF)

    private fun u32Be(b: ByteArray, off: Int): Long =
        ((b[off].toLong() and 0xFF) shl 24) or
            ((b[off + 1].toLong() and 0xFF) shl 16) or
            ((b[off + 2].toLong() and 0xFF) shl 8) or
            (b[off + 3].toLong() and 0xFF)

    private fun parseExtended80Be(b: ByteArray, off: Int): Double {
        val exp = (((b[off].toInt() and 0x7F) shl 8) or (b[off + 1].toInt() and 0xFF)) - 16383
        var mantissa = 0.0
        for (i in 0 until 8) {
            mantissa = mantissa * 256.0 + (b[off + 2 + i].toInt() and 0xFF)
        }
        return (mantissa / 2.0.pow(63.0)) * 2.0.pow(exp)
    }
}
