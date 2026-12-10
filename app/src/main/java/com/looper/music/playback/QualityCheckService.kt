package com.looper.music.playback

import android.content.Context
import com.looper.music.R
import com.looper.music.core.preferences.AppJsonStore
import com.looper.music.playback.analyze.AudioAnalysisData
import com.looper.music.playback.analyze.SpectrogramEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class QualityReport(
    val verdict: String = "inconclusive",
    val lossyCodec: String = "",
    val cutoffHz: Int = 0,
    val bitDepth: String = "",
    val full: Boolean = false,
) {
    companion object {
        val Inconclusive = QualityReport(verdict = "inconclusive")

        fun fromAnalysisData(data: AudioAnalysisData, full: Boolean): QualityReport {
            val cutoffHz = data.spectralCutoffHz?.toInt() ?: 0
            val nyquist = data.sampleRate / 2
            val verdict = when {
                data.sampleRate <= 0 || data.durationSeconds <= 0.0 -> "inconclusive"
                cutoffHz > 0 && nyquist > 0 && cutoffHz < 16_500 -> "lossy"
                cutoffHz > 0 && nyquist > 22_050 && cutoffHz < 20_500 -> "limited"
                data.bitsPerSample >= 24 && data.dynamicRangeDb in 0.1..50.0 -> "clean"
                else -> "clean"
            }
            return QualityReport(
                verdict = verdict,
                lossyCodec = if (verdict == "lossy") data.codec else "",
                cutoffHz = cutoffHz,
                bitDepth = if (data.bitsPerSample >= 24 && data.bitDepth == "16-bit") "padded" else "",
                full = full,
            )
        }
    }
}

/**
 * Runs and caches lossless/fake-lossless quality checks for local FLAC files.
 * Mirrors `QualityCheckService` from `quality_check_service.dart`.
 */
@Singleton
class QualityCheckService @Inject constructor(
    private val jsonStore: AppJsonStore,
    private val spectrogramEngine: SpectrogramEngine,
) {
    private val memory = ConcurrentHashMap<String, QualityReport>()

    fun cachedSync(path: String): QualityReport? = memory[path]

    suspend fun loadCached(path: String): QualityReport? = withContext(Dispatchers.IO) {
        memory[path]?.let { return@withContext it }
        if (!isCheckableFlac(path)) return@withContext null
        val key = cacheKey(path) ?: return@withContext null
        val store = readStore()
        val report = store[key] ?: return@withContext null
        memory[path] = report
        report
    }

    suspend fun check(path: String, full: Boolean = false): QualityReport = withContext(Dispatchers.IO) {
        if (!isCheckableFlac(path)) return@withContext QualityReport.Inconclusive
        val key = cacheKey(path) ?: return@withContext QualityReport.Inconclusive

        val store = readStore().toMutableMap()
        val existing = store[key]
        if (existing != null && (!full || existing.full)) {
            memory[path] = existing
            return@withContext existing
        }

        val analysis = spectrogramEngine.runAnalysis(path)
        val report = QualityReport.fromAnalysisData(analysis, full = full)
        memory[path] = report
        store[key] = report
        jsonStore.putJson(STORE_KEY, store)
        report
    }

    private suspend fun readStore(): Map<String, QualityReport> =
        jsonStore.getJson<Map<String, QualityReport>>(STORE_KEY) ?: emptyMap()

    companion object {
        private const val STORE_KEY = "quality_reports"

        fun isCheckableFlac(path: String): Boolean =
            path.endsWith(".flac", ignoreCase = true) &&
                !path.startsWith("http://") &&
                !path.startsWith("https://") &&
                !path.startsWith("yt:") &&
                !path.startsWith("src:") &&
                !path.startsWith("content://")

        fun isSuspect(report: QualityReport?): Boolean =
            report != null && (report.verdict == "lossy" || report.verdict == "upscaled")

        fun describe(context: Context, report: QualityReport): String = when (report.verdict) {
            "clean" -> context.getString(R.string.qualityCheckClean)
            "lossy" -> {
                val codec = report.lossyCodec.uppercase()
                val cutoff = if (report.cutoffHz > 0) "${(report.cutoffHz / 1000.0).toInt()} kHz" else ""
                when {
                    codec.isNotEmpty() && cutoff.isNotEmpty() ->
                        context.getString(R.string.qualityCheckLossyCodecCutoff, codec, cutoff)
                    codec.isNotEmpty() ->
                        context.getString(R.string.qualityCheckLossyCodec, codec)
                    else -> context.getString(R.string.qualityCheckSuspect)
                }
            }
            "upscaled" -> if (report.bitDepth == "padded" || report.bitDepth == "near_16bit") {
                context.getString(R.string.qualityCheckPadded24)
            } else {
                context.getString(R.string.qualityCheckSuspect)
            }
            "suspect" -> context.getString(R.string.qualityCheckSuspect)
            "limited" -> if (report.cutoffHz > 0) {
                val cutoff = "${(report.cutoffHz / 1000.0).toInt()} kHz"
                context.getString(R.string.qualityCheckLimitedCutoff, cutoff)
            } else {
                context.getString(R.string.qualityCheckLimited)
            }
            "corrupt" -> context.getString(R.string.qualityCheckCorrupt)
            else -> context.getString(R.string.qualityCheckInconclusive)
        }

        private fun cacheKey(path: String): String? = runCatching {
            val file = File(path)
            if (!file.exists()) return null
            "$path|${file.length()}|${file.lastModified()}"
        }.getOrNull()
    }
}
