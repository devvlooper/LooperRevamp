package com.looper.music.playback.analyze

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

@Serializable
data class ChannelAnalysisStats(
    val channel: Int,
    val peakDb: Double? = null,
    val rmsDb: Double? = null,
    val dynamicRangeDb: Double? = null,
    val peakCount: Int = 0,
)

class SpectrogramData(
    val magnitudes: List<FloatArray>,
    val sampleRate: Int,
    val freqBins: Int,
    val durationSeconds: Double,
    val maxFreqHz: Double,
    val sliceCount: Int,
) {
    /**
     * Downsamples the `[sliceCount][freqBins]` STFT matrix into `[targetSlices][targetBins]`
     * for lightweight UI canvas / thermal rendering.
     */
    fun downsampleBins(targetSlices: Int = 300, targetBins: Int = 400): List<FloatArray> {
        if (magnitudes.isEmpty() || freqBins <= 0 || targetSlices <= 0 || targetBins <= 0) {
            return emptyList()
        }
        val outSlices = min(targetSlices, magnitudes.size)
        val outBins = min(targetBins, freqBins)
        val out = ArrayList<FloatArray>(outSlices)

        for (sx in 0 until outSlices) {
            val srcSliceStart = (sx * magnitudes.size) / outSlices
            val srcSliceEnd = max(srcSliceStart + 1, ((sx + 1) * magnitudes.size) / outSlices)
            val row = FloatArray(outBins)
            for (bx in 0 until outBins) {
                val srcBinStart = (bx * freqBins) / outBins
                val srcBinEnd = max(srcBinStart + 1, ((bx + 1) * freqBins) / outBins)
                var maxDb = -200f
                for (si in srcSliceStart until min(srcSliceEnd, magnitudes.size)) {
                    val slice = magnitudes[si]
                    for (bi in srcBinStart until min(srcBinEnd, slice.size)) {
                        if (slice[bi] > maxDb) maxDb = slice[bi]
                    }
                }
                row[bx] = maxDb
            }
            out += row
        }
        return out
    }
}

@Serializable
data class AudioAnalysisData(
    val cacheVersion: Int = CACHE_VERSION,
    val filePath: String,
    val fileSize: Long,
    val codec: String = "",
    val container: String = "",
    val decodedSampleFormat: String = "",
    val sampleRate: Int,
    val channels: Int,
    val channelLayout: String = "",
    val bitsPerSample: Int,
    val durationSeconds: Double,
    val bitrateBps: Int,
    val bitDepth: String,
    val dynamicRangeDb: Double,
    val peakAmplitudeDb: Double,
    val rmsLevelDb: Double,
    val integratedLufs: Double? = null,
    val truePeakDb: Double? = null,
    val clippingSamples: Int = 0,
    val spectralCutoffHz: Double? = null,
    val channelStats: List<ChannelAnalysisStats> = emptyList(),
    val totalSamples: Long,
    @Transient val spectrum: SpectrogramData? = null,
) {
    companion object {
        const val CACHE_VERSION = 4
    }
}

/**
 * Decodes local audio files via Android [MediaExtractor] + [MediaCodec],
 * computes 300-slice x 8192-point Hann-windowed radix-2 Cooley-Tukey FFT
 * spectrograms, acoustic metrics (peak dBFS, RMS dBFS, dynamic range,
 * clipping count, integrated LUFS, true peak dBTP, -60 dB spectral cutoff),
 * and caches both JSON metadata (`cacheVersion = 4`) and 800x400 Spek-palette
 * PNGs under `<filesDir>/audio_analysis_cache/`.
 */
@Singleton
class SpectrogramEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val json: Json,
) {
    private val cacheDir: File by lazy {
        File(context.filesDir, CACHE_DIR_NAME).apply { mkdirs() }
    }

    fun isSupported(filePath: String): Boolean {
        val ext = filePath.substringAfterLast('.', "").lowercase()
        return ".$ext" in SUPPORTED_EXTENSIONS
    }

    suspend fun loadCached(filePath: String): AudioAnalysisData? = withContext(Dispatchers.IO) {
        val file = File(filePath)
        if (!file.exists()) return@withContext null
        val key = cacheKey(filePath)
        val jsonFile = File(cacheDir, "$key.json")
        if (!jsonFile.exists()) return@withContext null
        runCatching {
            val data = json.decodeFromString<AudioAnalysisData>(jsonFile.readText())
            if (data.cacheVersion != AudioAnalysisData.CACHE_VERSION) return@withContext null
            if (data.fileSize != file.length()) return@withContext null
            data
        }.getOrNull()
    }

    suspend fun loadCachedBitmap(filePath: String): Bitmap? = withContext(Dispatchers.IO) {
        val pngFile = File(cacheDir, "${cacheKey(filePath)}.png")
        if (!pngFile.exists()) return@withContext null
        runCatching { BitmapFactory.decodeFile(pngFile.absolutePath) }.getOrNull()
    }

    suspend fun clearCache(filePath: String) = withContext(Dispatchers.IO) {
        val key = cacheKey(filePath)
        File(cacheDir, "$key.json").delete()
        File(cacheDir, "$key.png").delete()
    }

    suspend fun analyze(
        filePath: String,
        forceRefresh: Boolean = false,
    ): Pair<AudioAnalysisData, Bitmap?> = withContext(Dispatchers.IO) {
        if (forceRefresh) {
            clearCache(filePath)
        } else {
            val cached = loadCached(filePath)
            if (cached != null) {
                val bmp = loadCachedBitmap(filePath)
                if (bmp != null) return@withContext cached to bmp
            }
        }

        val data = runAnalysis(filePath)
        val bitmap = data.spectrum?.takeIf { it.sliceCount > 0 }?.let { spectrum ->
            renderSpectrogramBitmap(spectrum, width = RENDER_WIDTH, height = RENDER_HEIGHT)
        }

        saveToCache(filePath, data, bitmap)
        data to bitmap
    }

    suspend fun runAnalysis(filePath: String): AudioAnalysisData = withContext(Dispatchers.IO) {
        val file = File(filePath)
        require(file.exists() && file.canRead()) { "Audio file not accessible: $filePath" }
        val fileSize = file.length()
        val headerInfo = AudioHeaderAnalyzer.inspect(file)

        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(filePath)
            var audioTrackIndex = -1
            var trackFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    trackFormat = fmt
                    break
                }
            }
            require(audioTrackIndex >= 0 && trackFormat != null) { "No audio track found in $filePath" }
            extractor.selectTrack(audioTrackIndex)

            val mime = trackFormat.getString(MediaFormat.KEY_MIME).orEmpty()
            var sampleRate = trackFormat.getIntOrDefault(MediaFormat.KEY_SAMPLE_RATE, headerInfo?.sampleRateHz ?: 44_100)
            var channels = trackFormat.getIntOrDefault(MediaFormat.KEY_CHANNEL_COUNT, headerInfo?.channels ?: 2)
                .coerceAtLeast(1)
            val durationUs = trackFormat.getLongOrDefault(MediaFormat.KEY_DURATION, (headerInfo?.durationMs ?: 0L) * 1000L)
            val bitrateBps = trackFormat.getIntOrDefault(
                MediaFormat.KEY_BIT_RATE,
                (headerInfo?.bitrateKbps ?: 0) * 1000,
            )
            var pcmEncoding = trackFormat.getIntOrDefault(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT)

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(trackFormat, null, null, 0)
            codec.start()

            val estimatedFrames = if (durationUs > 0L) {
                ((durationUs / 1_000_000.0) * sampleRate).toLong().coerceAtLeast(FFT_SIZE.toLong())
            } else {
                0L
            }

            val sliceCollector = SliceCollector(estimatedFrames, FFT_SIZE, NUM_SLICES)
            val acc = PcmStatsAccumulator(channels, sampleRate)

            val bufferInfo = MediaCodec.BufferInfo()
            var sawInputEos = false
            var sawOutputEos = false

            while (!sawOutputEos) {
                coroutineContext.ensureActive()

                if (!sawInputEos) {
                    val inIdx = codec.dequeueInputBuffer(TIMEOUT_US)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            val sampleSize = extractor.readSampleData(inBuf, 0)
                            if (sampleSize < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                sawInputEos = true
                            } else {
                                codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(bufferInfo, TIMEOUT_US)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFmt = codec.outputFormat
                        sampleRate = outFmt.getIntOrDefault(MediaFormat.KEY_SAMPLE_RATE, sampleRate)
                        channels = outFmt.getIntOrDefault(MediaFormat.KEY_CHANNEL_COUNT, channels).coerceAtLeast(1)
                        pcmEncoding = outFmt.getIntOrDefault(MediaFormat.KEY_PCM_ENCODING, pcmEncoding)
                        acc.updateFormat(channels, sampleRate)
                    }
                    outIdx >= 0 -> {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && bufferInfo.size > 0) {
                            outBuf.position(bufferInfo.offset)
                            outBuf.limit(bufferInfo.offset + bufferInfo.size)
                            processPcmBuffer(outBuf, pcmEncoding, channels, acc, sliceCollector)
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            sawOutputEos = true
                        }
                    }
                }
            }

            val totalFrames = acc.totalFrames
            val durationSec = if (sampleRate > 0 && totalFrames > 0) {
                totalFrames.toDouble() / sampleRate.toDouble()
            } else {
                durationUs / 1_000_000.0
            }

            val windows = sliceCollector.finalizeWindows()
            val spectrum = if (windows.isNotEmpty()) {
                computeSpectrum(windows, sampleRate, durationSec)
            } else {
                null
            }
            val cutoffHz = spectrum?.let(::estimateSpectralCutoffHz)

            val ext = file.extension.uppercase()
            val codecName = headerInfo?.codec?.takeIf { it.isNotBlank() } ?: ext
            val bits = headerInfo?.bitsPerSample?.takeIf { it > 0 } ?: bitsForEncoding(pcmEncoding)
            val effectiveBitrate = if (bitrateBps > 0) {
                bitrateBps
            } else if (durationSec > 0.0) {
                ((fileSize * 8.0) / durationSec).roundToInt()
            } else {
                0
            }

            val stats = acc.finalizeStats()
            AudioAnalysisData(
                filePath = filePath,
                fileSize = fileSize,
                codec = codecName,
                container = ext,
                decodedSampleFormat = labelForEncoding(pcmEncoding),
                sampleRate = sampleRate,
                channels = channels,
                channelLayout = channelLayoutLabel(channels),
                bitsPerSample = bits,
                durationSeconds = durationSec,
                bitrateBps = effectiveBitrate,
                bitDepth = if (bits > 0) "$bits-bit" else "N/A",
                dynamicRangeDb = stats.dynamicRangeDb,
                peakAmplitudeDb = stats.peakDb,
                rmsLevelDb = stats.rmsDb,
                integratedLufs = stats.integratedLufs,
                truePeakDb = stats.truePeakDb,
                clippingSamples = stats.clippingSamples,
                spectralCutoffHz = cutoffHz,
                channelStats = stats.channelStats,
                totalSamples = totalFrames * channels,
                spectrum = spectrum,
            )
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun processPcmBuffer(
        buf: ByteBuffer,
        pcmEncoding: Int,
        channels: Int,
        acc: PcmStatsAccumulator,
        sliceCollector: SliceCollector,
    ) {
        buf.order(ByteOrder.LITTLE_ENDIAN)
        when (pcmEncoding) {
            AudioFormat.ENCODING_PCM_FLOAT -> {
                val floats = buf.remaining() / 4
                val frames = floats / channels
                for (f in 0 until frames) {
                    var mono = 0.0
                    for (c in 0 until channels) {
                        val s = buf.float.toDouble().coerceIn(-1.5, 1.5)
                        acc.pushChannelSample(c, s)
                        mono += s
                    }
                    acc.finishFrame()
                    sliceCollector.pushMonoSample((mono / channels).toFloat())
                }
            }
            AudioFormat.ENCODING_PCM_8BIT -> {
                val frames = buf.remaining() / channels
                for (f in 0 until frames) {
                    var mono = 0.0
                    for (c in 0 until channels) {
                        val raw = (buf.get().toInt() and 0xFF) - 128
                        val s = raw / 128.0
                        acc.pushChannelSample(c, s)
                        mono += s
                    }
                    acc.finishFrame()
                    sliceCollector.pushMonoSample((mono / channels).toFloat())
                }
            }
            PCM_24BIT_PACKED -> {
                val frames = buf.remaining() / (3 * channels)
                for (f in 0 until frames) {
                    var mono = 0.0
                    for (c in 0 until channels) {
                        val b0 = buf.get().toInt() and 0xFF
                        val b1 = buf.get().toInt() and 0xFF
                        val b2 = buf.get().toInt()
                        val raw = (b0 or (b1 shl 8) or (b2 shl 16))
                        val s = raw / 8_388_608.0
                        acc.pushChannelSample(c, s)
                        mono += s
                    }
                    acc.finishFrame()
                    sliceCollector.pushMonoSample((mono / channels).toFloat())
                }
            }
            PCM_32BIT -> {
                val frames = buf.remaining() / (4 * channels)
                for (f in 0 until frames) {
                    var mono = 0.0
                    for (c in 0 until channels) {
                        val s = buf.int / 2_147_483_648.0
                        acc.pushChannelSample(c, s)
                        mono += s
                    }
                    acc.finishFrame()
                    sliceCollector.pushMonoSample((mono / channels).toFloat())
                }
            }
            else -> { // ENCODING_PCM_16BIT
                val frames = buf.remaining() / (2 * channels)
                for (f in 0 until frames) {
                    var mono = 0.0
                    for (c in 0 until channels) {
                        val s = buf.short / 32_768.0
                        acc.pushChannelSample(c, s)
                        mono += s
                    }
                    acc.finishFrame()
                    sliceCollector.pushMonoSample((mono / channels).toFloat())
                }
            }
        }
    }

    private suspend fun computeSpectrum(
        windows: List<FloatArray>,
        sampleRate: Int,
        durationSec: Double,
    ): SpectrogramData {
        val magnitudes = ArrayList<FloatArray>(windows.size)
        val hann = hannWindow(FFT_SIZE)
        val fftBuf = DoubleArray(FFT_SIZE * 2)

        for (window in windows) {
            coroutineContext.ensureActive()
            for (j in 0 until FFT_SIZE) {
                fftBuf[j * 2] = window[j].toDouble() * hann[j]
                fftBuf[j * 2 + 1] = 0.0
            }
            fftInPlace(fftBuf, FFT_SIZE)

            val mags = FloatArray(FREQ_BINS)
            for (j in 0 until FREQ_BINS) {
                val re = fftBuf[j * 2]
                val im = fftBuf[j * 2 + 1]
                val mag = max(1e-10, hypot(re, im))
                mags[j] = (20.0 * log10(mag)).toFloat()
            }
            magnitudes += mags
        }

        return SpectrogramData(
            magnitudes = magnitudes,
            sampleRate = sampleRate,
            freqBins = FREQ_BINS,
            durationSeconds = durationSec,
            maxFreqHz = sampleRate / 2.0,
            sliceCount = magnitudes.size,
        )
    }

    private fun estimateSpectralCutoffHz(spectrum: SpectrogramData): Double? {
        if (spectrum.magnitudes.isEmpty() || spectrum.freqBins <= 0) return null
        val averages = DoubleArray(spectrum.freqBins)
        for (slice in spectrum.magnitudes) {
            val limit = min(slice.size, spectrum.freqBins)
            for (i in 0 until limit) {
                averages[i] += slice[i].toDouble()
            }
        }

        val startBin = max(1, floor(20.0 / spectrum.maxFreqHz * spectrum.freqBins).toInt())
        var peak = Double.NEGATIVE_INFINITY
        for (i in startBin until averages.size) {
            averages[i] /= spectrum.magnitudes.size.toDouble()
            if (averages[i] > peak) peak = averages[i]
        }
        if (!peak.isFinite()) return null

        val threshold = peak - 60.0
        var cutoffBin = 0
        for (i in averages.size - 1 downTo startBin) {
            if (averages[i] >= threshold) {
                cutoffBin = i
                break
            }
        }
        if (cutoffBin <= 0) return null
        return cutoffBin.toDouble() / spectrum.freqBins.toDouble() * spectrum.maxFreqHz
    }

    private fun saveToCache(filePath: String, data: AudioAnalysisData, bitmap: Bitmap?) {
        runCatching {
            val key = cacheKey(filePath)
            File(cacheDir, "$key.json").writeText(json.encodeToString(data))
            if (bitmap != null) {
                FileOutputStream(File(cacheDir, "$key.png")).use { fos ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
                }
            }
        }
    }

    private class SliceCollector(
        estimatedFrames: Long,
        private val fftSize: Int,
        private val numSlices: Int,
    ) {
        private val knownDuration = estimatedFrames > 0L
        private val totalStride: Long = if (knownDuration) {
            max(fftSize.toLong(), estimatedFrames / numSlices)
        } else {
            fftSize.toLong()
        }

        private val windows = ArrayList<FloatArray>(numSlices)
        private var currentWindow: FloatArray? = null
        private var currentWindowPos = 0
        private var nextWindowStartFrame = 0L
        private var frameIndex = 0L

        // Fallback buffer for unknown duration (capped at ~16M samples = 64MB)
        private val unknownSamples = if (knownDuration) null else ArrayList<FloatArray>()
        private var currentBlock = if (knownDuration) null else FloatArray(BLOCK_SIZE)
        private var currentBlockPos = 0
        private var unknownTotalSamples = 0L

        fun pushMonoSample(sample: Float) {
            if (knownDuration) {
                if (windows.size >= numSlices) {
                    frameIndex++
                    return
                }
                if (currentWindow == null && frameIndex >= nextWindowStartFrame) {
                    currentWindow = FloatArray(fftSize)
                    currentWindowPos = 0
                }
                currentWindow?.let { win ->
                    win[currentWindowPos++] = sample
                    if (currentWindowPos >= fftSize) {
                        windows += win
                        currentWindow = null
                        nextWindowStartFrame = windows.size.toLong() * totalStride
                    }
                }
                frameIndex++
            } else if (unknownTotalSamples < MAX_UNKNOWN_SAMPLES) {
                val block = currentBlock ?: return
                block[currentBlockPos++] = sample
                unknownTotalSamples++
                if (currentBlockPos >= BLOCK_SIZE) {
                    unknownSamples?.add(block)
                    currentBlock = FloatArray(BLOCK_SIZE)
                    currentBlockPos = 0
                }
            }
        }

        fun finalizeWindows(): List<FloatArray> {
            if (knownDuration) return windows
            val blocks = unknownSamples ?: return emptyList()
            if (currentBlockPos > 0) {
                currentBlock?.let { blocks += it.copyOf(currentBlockPos) }
            }
            if (unknownTotalSamples < fftSize) return emptyList()
            val flat = FloatArray(unknownTotalSamples.toInt())
            var off = 0
            for (b in blocks) {
                System.arraycopy(b, 0, flat, off, b.size)
                off += b.size
            }
            var step = flat.size / numSlices
            var count = numSlices
            if (step < fftSize) {
                step = fftSize
                count = flat.size / fftSize
            }
            val out = ArrayList<FloatArray>(count)
            for (i in 0 until count) {
                val start = i * step
                if (start + fftSize > flat.size) break
                out += flat.copyOfRange(start, start + fftSize)
            }
            return out
        }

        companion object {
            private const val BLOCK_SIZE = 65_536
            private const val MAX_UNKNOWN_SAMPLES = 16_000_000L
        }
    }

    private class PcmStatsAccumulator(
        private var channels: Int,
        private var sampleRate: Int,
    ) {
        var totalFrames: Long = 0L
            private set

        private var chanPeak = DoubleArray(channels)
        private var chanSumSq = DoubleArray(channels)
        private var chanClip = IntArray(channels)
        private var chanPrev = DoubleArray(channels)
        private var chanTruePeak = DoubleArray(channels)

        // 400ms block accumulator for gated integrated LUFS approximation
        private var blockFrames = 0
        private var blockTargetFrames = max(1, (sampleRate * 0.4).roundToInt())
        private var blockEnergy = 0.0
        private val blockLoudness = ArrayList<Double>()

        fun updateFormat(newChannels: Int, newSampleRate: Int) {
            if (newChannels != channels) {
                channels = newChannels.coerceAtLeast(1)
                chanPeak = chanPeak.copyOf(channels)
                chanSumSq = chanSumSq.copyOf(channels)
                chanClip = chanClip.copyOf(channels)
                chanPrev = chanPrev.copyOf(channels)
                chanTruePeak = chanTruePeak.copyOf(channels)
            }
            if (newSampleRate != sampleRate && newSampleRate > 0) {
                sampleRate = newSampleRate
                blockTargetFrames = max(1, (sampleRate * 0.4).roundToInt())
            }
        }

        fun pushChannelSample(c: Int, s: Double) {
            if (c >= channels) return
            val a = abs(s)
            if (a > chanPeak[c]) chanPeak[c] = a
            chanSumSq[c] += s * s
            if (a >= 0.9999) chanClip[c]++

            // Simple 4x linear/cubic mid-point oversample estimate for true peak
            val mid = 0.5 * (chanPrev[c] + s)
            val tp = max(a, abs(mid))
            if (tp > chanTruePeak[c]) chanTruePeak[c] = tp
            chanPrev[c] = s

            blockEnergy += s * s
        }

        fun finishFrame() {
            totalFrames++
            blockFrames++
            if (blockFrames >= blockTargetFrames) {
                val meanPower = blockEnergy / (blockFrames.toDouble() * channels.toDouble()).coerceAtLeast(1.0)
                if (meanPower > 1e-12) {
                    val lufs = -0.691 + 10.0 * log10(meanPower)
                    if (lufs >= -70.0) blockLoudness += lufs
                }
                blockFrames = 0
                blockEnergy = 0.0
            }
        }

        data class FinalStats(
            val peakDb: Double,
            val rmsDb: Double,
            val dynamicRangeDb: Double,
            val integratedLufs: Double?,
            val truePeakDb: Double?,
            val clippingSamples: Int,
            val channelStats: List<ChannelAnalysisStats>,
        )

        fun finalizeStats(): FinalStats {
            if (totalFrames <= 0L) {
                return FinalStats(-100.0, -100.0, 0.0, null, null, 0, emptyList())
            }
            var globalPeak = 0.0
            var globalSumSq = 0.0
            var globalTruePeak = 0.0
            var totalClip = 0
            val perChan = ArrayList<ChannelAnalysisStats>(channels)

            for (c in 0 until channels) {
                if (chanPeak[c] > globalPeak) globalPeak = chanPeak[c]
                if (chanTruePeak[c] > globalTruePeak) globalTruePeak = chanTruePeak[c]
                globalSumSq += chanSumSq[c]
                totalClip += chanClip[c]

                val cPeakDb = if (chanPeak[c] > 0.0) 20.0 * log10(chanPeak[c]) else -100.0
                val cRms = sqrt(chanSumSq[c] / totalFrames.toDouble())
                val cRmsDb = if (cRms > 0.0) 20.0 * log10(cRms) else -100.0
                perChan += ChannelAnalysisStats(
                    channel = c,
                    peakDb = cPeakDb,
                    rmsDb = cRmsDb,
                    dynamicRangeDb = cPeakDb - cRmsDb,
                    peakCount = chanClip[c],
                )
            }

            val peakDb = if (globalPeak > 0.0) 20.0 * log10(globalPeak) else -100.0
            val rms = sqrt(globalSumSq / (totalFrames.toDouble() * channels.toDouble()))
            val rmsDb = if (rms > 0.0) 20.0 * log10(rms) else -100.0
            val truePeakDb = if (globalTruePeak > 0.0) 20.0 * log10(globalTruePeak) else null

            // ITU-R BS.1770 relative gate (-10 LU below ungated average)
            val lufs = if (blockLoudness.isNotEmpty()) {
                val ungatedAvg = blockLoudness.average()
                val relGate = ungatedAvg - 10.0
                val gated = blockLoudness.filter { it >= relGate }
                if (gated.isNotEmpty()) gated.average() else ungatedAvg
            } else null

            return FinalStats(
                peakDb = peakDb,
                rmsDb = rmsDb,
                dynamicRangeDb = peakDb - rmsDb,
                integratedLufs = lufs,
                truePeakDb = truePeakDb,
                clippingSamples = totalClip,
                channelStats = perChan,
            )
        }
    }

    private fun MediaFormat.getIntOrDefault(key: String, default: Int): Int =
        if (containsKey(key)) getInteger(key) else default

    private fun MediaFormat.getLongOrDefault(key: String, default: Long): Long =
        if (containsKey(key)) getLong(key) else default

    private fun bitsForEncoding(enc: Int): Int = when (enc) {
        AudioFormat.ENCODING_PCM_8BIT -> 8
        AudioFormat.ENCODING_PCM_16BIT -> 16
        PCM_24BIT_PACKED -> 24
        PCM_32BIT, AudioFormat.ENCODING_PCM_FLOAT -> 32
        else -> 16
    }

    private fun labelForEncoding(enc: Int): String = when (enc) {
        AudioFormat.ENCODING_PCM_8BIT -> "u8"
        AudioFormat.ENCODING_PCM_16BIT -> "s16"
        PCM_24BIT_PACKED -> "s24"
        PCM_32BIT -> "s32"
        AudioFormat.ENCODING_PCM_FLOAT -> "flt"
        else -> "s16"
    }

    private fun channelLayoutLabel(channels: Int): String = when (channels) {
        1 -> "mono"
        2 -> "stereo"
        6 -> "5.1"
        8 -> "7.1"
        else -> "$channels ch"
    }

    companion object {
        const val FFT_SIZE = 8_192
        const val NUM_SLICES = 300
        const val FREQ_BINS = FFT_SIZE / 2
        const val RENDER_WIDTH = 800
        const val RENDER_HEIGHT = 400
        private const val CACHE_DIR_NAME = "audio_analysis_cache"
        private const val TIMEOUT_US = 10_000L
        private const val PCM_24BIT_PACKED = 21
        private const val PCM_32BIT = 22

        val SUPPORTED_EXTENSIONS = setOf(
            ".flac", ".mp3", ".m4a", ".mp4", ".aac", ".ac3", ".eac3",
            ".opus", ".ogg", ".wav", ".wma", ".mka", ".wv", ".ape",
            ".tta", ".aif", ".aiff",
        )

        /**
         * 64-bit FNV-1a hash matching `AudioAnalysisCard._cacheKey`.
         */
        fun cacheKey(filePath: String): String {
            var hash = -0x340d631b7bdddcdbL // 0xcbf29ce484222325
            for (b in filePath.toByteArray(Charsets.UTF_8)) {
                hash = hash xor (b.toLong() and 0xFFL)
                hash = (hash * 0x100000001b3L) and 0x7FFF_FFFF_FFFF_FFFFL
            }
            return hash.toString(16)
        }

        fun hannWindow(size: Int): DoubleArray = DoubleArray(size) { j ->
            0.5 * (1.0 - cos(2.0 * PI * j / (size - 1)))
        }

        /**
         * In-place iterative radix-2 Cooley-Tukey FFT on interleaved `[re, im, ...]` pairs.
         */
        fun fftInPlace(data: DoubleArray, n: Int) {
            var j = 0
            for (i in 0 until n) {
                if (i < j) {
                    val tr = data[i * 2]
                    val ti = data[i * 2 + 1]
                    data[i * 2] = data[j * 2]
                    data[i * 2 + 1] = data[j * 2 + 1]
                    data[j * 2] = tr
                    data[j * 2 + 1] = ti
                }
                var m = n shr 1
                while (m >= 1 && j >= m) {
                    j -= m
                    m = m shr 1
                }
                j += m
            }

            var size = 2
            while (size <= n) {
                val halfSize = size shr 1
                val angle = -2.0 * PI / size
                val wRe = cos(angle)
                val wIm = sin(angle)

                var i = 0
                while (i < n) {
                    var curRe = 1.0
                    var curIm = 0.0
                    for (k in 0 until halfSize) {
                        val evenIdx = (i + k) * 2
                        val oddIdx = (i + k + halfSize) * 2

                        val tRe = curRe * data[oddIdx] - curIm * data[oddIdx + 1]
                        val tIm = curRe * data[oddIdx + 1] + curIm * data[oddIdx]

                        data[oddIdx] = data[evenIdx] - tRe
                        data[oddIdx + 1] = data[evenIdx + 1] - tIm
                        data[evenIdx] += tRe
                        data[evenIdx + 1] += tIm

                        val nextRe = curRe * wRe - curIm * wIm
                        curIm = curRe * wIm + curIm * wRe
                        curRe = nextRe
                    }
                    i += size
                }
                size = size shl 1
            }
        }

        private fun sin(x: Double): Double = kotlin.math.sin(x)

        /**
         * Renders [spectrum] into an ARGB_8888 [Bitmap] (`800x400`) mapped across a
         * 90 dB dynamic range using the 9-stop Spek thermal color ramp.
         */
        fun renderSpectrogramBitmap(
            spectrum: SpectrogramData,
            width: Int = RENDER_WIDTH,
            height: Int = RENDER_HEIGHT,
        ): Bitmap {
            val slices = spectrum.magnitudes
            val pixels = IntArray(width * height) { 0xFF000000.toInt() }
            if (slices.isEmpty() || spectrum.freqBins <= 0) {
                return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
            }

            var minDb = 0.0
            var maxDb = -200.0
            for (slice in slices) {
                for (db in slice) {
                    val d = db.toDouble()
                    if (d > maxDb) maxDb = d
                    if (d < minDb && d > -200.0) minDb = d
                }
            }
            minDb = max(minDb, maxDb - 90.0)
            val dbRange = maxDb - minDb
            if (dbRange <= 0.0) {
                return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
            }

            val freqBins = spectrum.freqBins
            for (px in 0 until width) {
                val t = ((px.toDouble() / width) * slices.size).toInt().coerceIn(0, slices.lastIndex)
                val slice = slices[t]
                for (py in 0 until height) {
                    val freqRatio = 1.0 - (py.toDouble() / height)
                    val f = (freqRatio * freqBins).toInt().coerceIn(0, freqBins - 1)
                    if (f >= slice.size) continue
                    val intensity = ((slice[f].toDouble() - minDb) / dbRange).coerceIn(0.0, 1.0)
                    pixels[py * width + px] = spekColorArgb(intensity)
                }
            }
            return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
        }

        /**
         * 9-stop Spek thermal palette (`intensity` in `[0.0, 1.0]`).
         */
        fun spekColorArgb(intensity: Double): Int {
            val v = intensity.coerceIn(0.0, 1.0)
            val r: Int
            val g: Int
            val b: Int
            when {
                v < 0.08 -> {
                    val t = v / 0.08
                    r = 0; g = 0; b = (t * 80).toInt()
                }
                v < 0.18 -> {
                    val t = (v - 0.08) / 0.10
                    r = (t * 50).toInt(); g = (t * 30).toInt(); b = (80 + t * 175).toInt()
                }
                v < 0.28 -> {
                    val t = (v - 0.18) / 0.10
                    r = (50 + t * 150).toInt(); g = (30 - t * 30).toInt(); b = (255 - t * 55).toInt()
                }
                v < 0.40 -> {
                    val t = (v - 0.28) / 0.12
                    r = (200 + t * 55).toInt(); g = 0; b = (200 - t * 200).toInt()
                }
                v < 0.52 -> {
                    val t = (v - 0.40) / 0.12
                    r = 255; g = (t * 100).toInt(); b = 0
                }
                v < 0.65 -> {
                    val t = (v - 0.52) / 0.13
                    r = 255; g = (100 + t * 80).toInt(); b = 0
                }
                v < 0.78 -> {
                    val t = (v - 0.65) / 0.13
                    r = 255; g = (180 + t * 55).toInt(); b = (t * 30).toInt()
                }
                v < 0.90 -> {
                    val t = (v - 0.78) / 0.12
                    r = 255; g = (235 + t * 20).toInt(); b = (30 + t * 100).toInt()
                }
                else -> {
                    val t = (v - 0.90) / 0.10
                    r = 255; g = 255; b = (130 + t * 125).toInt()
                }
            }
            return (0xFF shl 24) or
                (r.coerceIn(0, 255) shl 16) or
                (g.coerceIn(0, 255) shl 8) or
                b.coerceIn(0, 255)
        }
    }
}
