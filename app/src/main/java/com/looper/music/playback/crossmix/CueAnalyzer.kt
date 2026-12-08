package com.looper.music.playback.crossmix

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Build
import com.looper.music.core.preferences.AppJsonStore
import com.looper.music.data.db.SongEntity
import com.looper.music.playback.LyricLine
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

@Serializable
data class CrossmixAnalysis(
    val songId: Long,
    val leadInMs: Int,
    val leadOutMs: Int,
    val hasFadeOut: Boolean,
    val bpm: Double? = null,
    val tempoConfidence: Double? = null,
    val beatGridMs: List<Int> = emptyList(),
    val energyProfile: List<Double> = emptyList(),
    val fileSize: Long? = null,
    val analyzedAt: Long? = null,
)

/**
 * Local PCM cue & energy analyzer using [MediaExtractor] + [MediaCodec], cached per `songId`
 * in `AppJsonStore("crossmix_analysis_v2_<id>")`.
 *
 * Detects `leadInMs` (`>= -45 dB`), `leadOutMs` (`>= -45 dB`), per-second RMS `energyProfile`,
 * `hasFadeOut`, BPM/beat grid via [BeatTracker], and `adjustTriggerForLyrics()`.
 */
@Singleton
class CueAnalyzer @Inject constructor(
    @ApplicationContext private val context: Context,
    private val jsonStore: AppJsonStore,
) {
    companion object {
        const val CACHE_PREFIX = "crossmix_analysis_v2_"

        /** -45 dB under peak amplitude: 10^(-45 / 20) ≈ 0.005623 */
        const val SILENCE_THRESHOLD_RATIO = 0.005623

        private const val LYRICS_SAFETY_BUFFER_MS = 300L
        private const val CODEC_TIMEOUT_US = 10_000L

        fun adjustTriggerForLyrics(
            desiredTriggerMs: Long,
            lyrics: List<LyricLine>,
            songDurationMs: Long = 0L,
        ): Long {
            if (lyrics.isEmpty()) return desiredTriggerMs
            for (line in lyrics) {
                val lineStart = line.startMs - LYRICS_SAFETY_BUFFER_MS
                val lineEnd = line.endMs + LYRICS_SAFETY_BUFFER_MS
                if (desiredTriggerMs in lineStart..lineEnd) {
                    return if (songDurationMs <= 0L || lineEnd <= songDurationMs) {
                        lineEnd
                    } else {
                        lineStart.coerceAtLeast(0L)
                    }
                }
            }
            return desiredTriggerMs
        }

        fun analyzePcm16(
            samples: ShortArray,
            sampleRate: Int,
            channels: Int,
            songId: Long,
            fileSize: Long? = null,
        ): CrossmixAnalysis {
            val totalFrames = samples.size / max(1, channels)
            val durationSeconds = totalFrames.toDouble() / max(1, sampleRate)

            var peak = 0.0
            for (s in samples) {
                val amp = abs(s.toInt()).toDouble()
                if (amp > peak) peak = amp
            }
            if (peak == 0.0) peak = 1.0

            val silenceThreshold = peak * SILENCE_THRESHOLD_RATIO

            var firstSoundFrame = 0
            for (frame in 0 until totalFrames) {
                var frameMax = 0.0
                for (c in 0 until channels) {
                    val v = abs(samples[frame * channels + c].toInt()).toDouble()
                    if (v > frameMax) frameMax = v
                }
                if (frameMax >= silenceThreshold) {
                    firstSoundFrame = frame
                    break
                }
            }

            var lastSoundFrame = max(0, totalFrames - 1)
            for (frame in (totalFrames - 1) downTo 0) {
                var frameMax = 0.0
                for (c in 0 until channels) {
                    val v = abs(samples[frame * channels + c].toInt()).toDouble()
                    if (v > frameMax) frameMax = v
                }
                if (frameMax >= silenceThreshold) {
                    lastSoundFrame = frame
                    break
                }
            }

            val leadInMs = ((firstSoundFrame.toDouble() / sampleRate) * 1000.0).roundToInt()
            val leadOutMs = ((lastSoundFrame.toDouble() / sampleRate) * 1000.0).roundToInt()

            val numSeconds = max(1, ceil(durationSeconds).toInt())
            val energyProfile = ArrayList<Double>(numSeconds)
            for (s in 0 until numSeconds) {
                val startFrame = s * sampleRate
                val endFrame = min(totalFrames, (s + 1) * sampleRate)
                if (startFrame >= endFrame) break
                var sumSq = 0.0
                var count = 0
                for (f in startFrame until endFrame) {
                    for (c in 0 until channels) {
                        val sVal = samples[f * channels + c] / 32768.0
                        sumSq += sVal * sVal
                        count++
                    }
                }
                energyProfile += if (count > 0) sqrt(sumSq / count) else 0.0
            }

            val hasFadeOut = computeHasFadeOut(energyProfile)
            val beatResult = BeatTracker.analyzePcm(samples, sampleRate, channels)

            return CrossmixAnalysis(
                songId = songId,
                leadInMs = leadInMs,
                leadOutMs = leadOutMs,
                hasFadeOut = hasFadeOut,
                bpm = if (beatResult.confidence >= BeatTracker.MIN_CONFIDENCE) beatResult.bpm else null,
                tempoConfidence = beatResult.confidence,
                beatGridMs = beatResult.beatTimestampsMs,
                energyProfile = energyProfile,
                fileSize = fileSize,
                analyzedAt = System.currentTimeMillis(),
            )
        }

        private fun computeHasFadeOut(energyProfile: List<Double>): Boolean {
            if (energyProfile.size < 4) return false
            val lastIdx = energyProfile.lastIndex
            val eLast = energyProfile[lastIdx]
            val ePrev = energyProfile[lastIdx - 1]
            val ePrev2 = energyProfile[lastIdx - 2]
            return (eLast < ePrev && ePrev < ePrev2) || eLast < 0.05
        }
    }

    suspend fun getOrAnalyze(song: SongEntity): CrossmixAnalysis? = withContext(Dispatchers.IO) {
        if (song.id <= 0L || song.path.isBlank() || song.isRemote) return@withContext null
        val cacheKey = "$CACHE_PREFIX${song.id}"
        val cached = jsonStore.getJson<CrossmixAnalysis>(cacheKey)
        if (cached != null) {
            return@withContext cached
        }

        val fresh = analyzeSong(song) ?: return@withContext null
        jsonStore.putJson(cacheKey, fresh)
        fresh
    }

    suspend fun analyzeSong(song: SongEntity): CrossmixAnalysis? = withContext(Dispatchers.IO) {
        if (song.isRemote || song.path.isBlank()) return@withContext null
        val durationMs = song.durationMs ?: 0L
        if (durationMs <= 0L) return@withContext null

        val fileSize = if (!song.path.startsWith("content://")) {
            File(song.path).takeIf { it.exists() }?.length()
        } else {
            null
        }

        decodeAndAnalyzeWithMediaCodec(song.id, song.path, fileSize)
    }

    private fun decodeAndAnalyzeWithMediaCodec(
        songId: Long,
        path: String,
        fileSize: Long?,
    ): CrossmixAnalysis? {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            if (path.startsWith("content://")) {
                extractor.setDataSource(context, Uri.parse(path), null)
            } else {
                val file = File(path)
                if (!file.exists() || !file.canRead()) return null
                extractor.setDataSource(path)
            }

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
            if (audioTrackIndex < 0 || trackFormat == null) return null

            extractor.selectTrack(audioTrackIndex)
            val mime = trackFormat.getString(MediaFormat.KEY_MIME) ?: return null
            var sampleRate = trackFormat.getIntegerOrDefault(MediaFormat.KEY_SAMPLE_RATE, 44_100)
            var channels = trackFormat.getIntegerOrDefault(MediaFormat.KEY_CHANNEL_COUNT, 2).coerceAtLeast(1)
            var pcmEncoding = AudioFormat.ENCODING_PCM_16BIT

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(trackFormat, null, null, 0)
            codec.start()

            // Streaming 10 ms hop accumulators (only ~240 KB for 5-min track)
            val hopPeaks = ArrayList<Float>(16_384)
            val hopRms = ArrayList<Float>(16_384)
            var hopFramesTarget = max(1, (sampleRate * BeatTracker.HOP_SECONDS).roundToInt())
            var curHopFrames = 0
            var curHopPeak = 0f
            var curHopSumSq = 0.0
            var curHopSamples = 0
            var globalPeak = 0f

            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false

            while (!outputDone) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(CODEC_TIMEOUT_US)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            val readSize = extractor.readSampleData(inBuf, 0)
                            if (readSize < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(inIdx, 0, readSize, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(bufferInfo, CODEC_TIMEOUT_US)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFmt = codec.outputFormat
                        sampleRate = outFmt.getIntegerOrDefault(MediaFormat.KEY_SAMPLE_RATE, sampleRate)
                        channels = outFmt.getIntegerOrDefault(MediaFormat.KEY_CHANNEL_COUNT, channels).coerceAtLeast(1)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                            pcmEncoding = outFmt.getIntegerOrDefault(MediaFormat.KEY_PCM_ENCODING, pcmEncoding)
                        }
                        hopFramesTarget = max(1, (sampleRate * BeatTracker.HOP_SECONDS).roundToInt())
                    }
                    outIdx >= 0 -> {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && bufferInfo.size > 0) {
                            outBuf.position(bufferInfo.offset)
                            outBuf.limit(bufferInfo.offset + bufferInfo.size)
                            outBuf.order(ByteOrder.LITTLE_ENDIAN)

                            val bytesPerSample = when (pcmEncoding) {
                                AudioFormat.ENCODING_PCM_FLOAT -> 4
                                AudioFormat.ENCODING_PCM_8BIT -> 1
                                else -> 2
                            }
                            val frameBytes = bytesPerSample * channels
                            val frames = if (frameBytes > 0) bufferInfo.size / frameBytes else 0

                            for (f in 0 until frames) {
                                var frameMax = 0f
                                for (c in 0 until channels) {
                                    val sampleNorm = readNormalizedSample(outBuf, pcmEncoding)
                                    val a = abs(sampleNorm)
                                    if (a > frameMax) frameMax = a
                                    curHopSumSq += sampleNorm * sampleNorm
                                    curHopSamples++
                                }
                                if (frameMax > curHopPeak) curHopPeak = frameMax
                                if (frameMax > globalPeak) globalPeak = frameMax
                                curHopFrames++

                                if (curHopFrames >= hopFramesTarget) {
                                    hopPeaks += curHopPeak
                                    hopRms += if (curHopSamples > 0) sqrt(curHopSumSq / curHopSamples).toFloat() else 0f
                                    curHopFrames = 0
                                    curHopPeak = 0f
                                    curHopSumSq = 0.0
                                    curHopSamples = 0
                                }
                            }
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
            }

            if (curHopFrames > 0) {
                hopPeaks += curHopPeak
                hopRms += if (curHopSamples > 0) sqrt(curHopSumSq / curHopSamples).toFloat() else 0f
            }

            if (hopPeaks.isEmpty()) return null

            val effectivePeak = if (globalPeak > 0f) globalPeak else 1f
            val threshold = effectivePeak * SILENCE_THRESHOLD_RATIO.toFloat()

            var firstHop = 0
            for (i in hopPeaks.indices) {
                if (hopPeaks[i] >= threshold) {
                    firstHop = i
                    break
                }
            }

            var lastHop = hopPeaks.lastIndex
            for (i in hopPeaks.lastIndex downTo 0) {
                if (hopPeaks[i] >= threshold) {
                    lastHop = i
                    break
                }
            }

            val leadInMs = firstHop * 10
            val leadOutMs = lastHop * 10

            // Per-second RMS energy profile (100 hops = 1 second)
            val numSeconds = max(1, ceil(hopRms.size / 100.0).toInt())
            val energyProfile = ArrayList<Double>(numSeconds)
            for (sec in 0 until numSeconds) {
                val startH = sec * 100
                val endH = min(hopRms.size, (sec + 1) * 100)
                if (startH >= endH) break
                var sumSq = 0.0
                for (h in startH until endH) {
                    val r = hopRms[h].toDouble()
                    sumSq += r * r
                }
                energyProfile += sqrt(sumSq / (endH - startH))
            }

            // Build 10ms onset flux for BeatTracker
            val onsetEnv = FloatArray(hopRms.size)
            var prevEnergy = 0f
            for (i in hopRms.indices) {
                val e = hopRms[i]
                onsetEnv[i] = max(0f, e - prevEnergy)
                prevEnergy = e
            }
            val beatResult = BeatTracker.analyzeOnsetEnvelope(onsetEnv)

            return CrossmixAnalysis(
                songId = songId,
                leadInMs = leadInMs,
                leadOutMs = leadOutMs,
                hasFadeOut = computeHasFadeOut(energyProfile),
                bpm = if (beatResult.confidence >= BeatTracker.MIN_CONFIDENCE) beatResult.bpm else null,
                tempoConfidence = beatResult.confidence,
                beatGridMs = beatResult.beatTimestampsMs,
                energyProfile = energyProfile,
                fileSize = fileSize,
                analyzedAt = System.currentTimeMillis(),
            )
        } catch (_: Exception) {
            return null
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun readNormalizedSample(buf: ByteBuffer, encoding: Int): Float = when (encoding) {
        AudioFormat.ENCODING_PCM_FLOAT -> buf.float.coerceIn(-1f, 1f)
        AudioFormat.ENCODING_PCM_8BIT -> ((buf.get().toInt() and 0xFF) - 128) / 128.0f
        else -> buf.short / 32768.0f
    }

    private fun MediaFormat.getIntegerOrDefault(key: String, defaultValue: Int): Int =
        if (containsKey(key)) getInteger(key) else defaultValue
}
