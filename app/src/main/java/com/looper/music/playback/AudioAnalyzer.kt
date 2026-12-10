package com.looper.music.playback

import com.looper.music.playback.analyze.AudioHeaderAnalyzer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

/**
 * Technical audio metadata for a local or streamed track.
 * Mirrors `AudioAnalysis` from `audio_analyzer.dart`.
 */
data class AudioAnalysis(
    val codec: String,
    val container: String,
    val sampleRate: Int,
    val channels: Int,
    val bitrate: Int,
    val bitsPerSample: Int,
    val duration: Double,
    val integratedLufs: Double? = null,
    val truePeakDb: Double? = null,
    val isrc: String? = null,
    val copyright: String? = null,
    val composer: String? = null,
    val label: String? = null,
    val encoder: String? = null,
) {
    val bitDepth: String get() = if (bitsPerSample > 0) "$bitsPerSample-bit" else "N/A"
}

/**
 * Inspects and caches technical audio parameters for local files and online streams.
 * Mirrors `AudioAnalyzer` from `audio_analyzer.dart`.
 */
object AudioAnalyzer {
    private val cache = ConcurrentHashMap<String, AudioAnalysis>()
    private val onlineFiles = ConcurrentHashMap<String, String>()

    private val _onlineSourceChanged = MutableStateFlow(0)
    val onlineSourceChanged: StateFlow<Int> = _onlineSourceChanged.asStateFlow()

    fun setOnlineSource(
        songPath: String,
        file: String? = null,
        stream: AudioAnalysis? = null,
    ) {
        onlineFiles.remove(songPath)
        cache.remove(songPath)
        if (file != null) onlineFiles[songPath] = file
        if (stream != null) cache[songPath] = stream
        _onlineSourceChanged.value += 1
    }

    fun getCachedAnalysis(path: String): AudioAnalysis? =
        cache[onlineFiles[path] ?: path]

    suspend fun analyze(path: String): AudioAnalysis? = withContext(Dispatchers.IO) {
        val filePath = onlineFiles[path] ?: path
        cache[filePath]?.let { return@withContext it }

        runCatching {
            val file = File(filePath)
            if (!file.exists()) return@withContext null
            val ext = file.extension.uppercase()
            val fileSize = file.length()
            val info = AudioHeaderAnalyzer.inspect(file) ?: return@withContext null

            val durationSec = info.durationMs / 1000.0
            val bitrateBps = if (info.bitrateKbps > 0) {
                info.bitrateKbps * 1000
            } else if (durationSec > 0.0) {
                ((fileSize * 8.0) / durationSec).roundToInt()
            } else {
                0
            }

            AudioAnalysis(
                codec = info.codec.ifEmpty {
                    if (ext == "WEBM") "OPUS" else ext.ifEmpty { "AUDIO" }
                },
                container = ext.ifEmpty { "FILE" },
                sampleRate = info.sampleRateHz,
                channels = info.channels,
                bitrate = bitrateBps,
                bitsPerSample = info.bitsPerSample,
                duration = durationSec,
            ).also { cache[filePath] = it }
        }.getOrNull()
    }
}
