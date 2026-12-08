package com.looper.music.playback.crossmix

import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class BeatTrackingResult(
    val bpm: Double,
    val confidence: Double,
    val beatTimestampsMs: List<Int>,
)

/**
 * Ellis dynamic-programming beat tracker & onset autocorrelation tempo analyzer
 * over 10 ms hop energy flux (`60..180 BPM`, 120 BPM log-Gaussian prior; skips beat
 * grid if `confidence < 0.35`).
 */
object BeatTracker {
    const val MIN_CONFIDENCE = 0.35
    const val MIN_BPM = 60.0
    const val MAX_BPM = 180.0
    const val HOP_SECONDS = 0.01 // 10 ms hop -> 100 frames/sec

    fun analyzePcm(
        samples: ShortArray,
        sampleRate: Int,
        channels: Int,
    ): BeatTrackingResult {
        if (samples.isEmpty() || sampleRate <= 0 || channels <= 0) {
            return BeatTrackingResult(bpm = 120.0, confidence = 0.0, beatTimestampsMs = emptyList())
        }

        val hopSize = max(1, (sampleRate * HOP_SECONDS).roundToInt())
        val totalFrames = samples.size / (channels * hopSize)
        if (totalFrames < 100) {
            return BeatTrackingResult(bpm = 120.0, confidence = 0.0, beatTimestampsMs = emptyList())
        }

        val onsetEnv = FloatArray(totalFrames)
        var prevEnergy = 0.0

        for (frame in 0 until totalFrames) {
            val sampleStart = frame * hopSize * channels
            val sampleEnd = min(samples.size, (frame + 1) * hopSize * channels)
            var frameSumSq = 0.0
            var count = 0
            for (i in sampleStart until sampleEnd) {
                val valNorm = samples[i] / 32768.0
                frameSumSq += valNorm * valNorm
                count++
            }
            val energy = if (count > 0) sqrt(frameSumSq / count) else 0.0
            val flux = max(0.0, energy - prevEnergy)
            onsetEnv[frame] = flux.toFloat()
            prevEnergy = energy
        }

        return analyzeOnsetEnvelope(onsetEnv)
    }

    /**
     * Runs local-average subtraction, autocorrelation (`60..180 BPM` with 120 BPM log-Gaussian
     * prior), and Ellis DP beat tracking on an already-computed 10 ms hop onset flux array.
     */
    fun analyzeOnsetEnvelope(onsetEnv: FloatArray): BeatTrackingResult {
        val totalFrames = onsetEnv.size
        if (totalFrames < 100) {
            return BeatTrackingResult(bpm = 120.0, confidence = 0.0, beatTimestampsMs = emptyList())
        }

        // Remove local average (window radius = 10 -> 21 frames = 210 ms)
        val winSize = 10
        val cleanOnset = FloatArray(totalFrames)
        for (i in 0 until totalFrames) {
            val start = max(0, i - winSize)
            val end = min(totalFrames, i + winSize + 1)
            var sum = 0.0
            for (j in start until end) {
                sum += onsetEnv[j]
            }
            val localAvg = sum / (end - start)
            cleanOnset[i] = max(0.0, onsetEnv[i] - localAvg).toFloat()
        }

        // Autocorrelation over 60..180 BPM at 100 frames/sec
        val minLag = (100.0 * 60.0 / MAX_BPM).roundToInt() // ~33 frames (180 BPM)
        val maxLag = (100.0 * 60.0 / MIN_BPM).roundToInt() // 100 frames (60 BPM)

        var bestCorr = 0.0
        var bestLag = 50 // default 120 BPM
        var sumAllCorr = 0.0
        var corrCount = 0

        for (lag in minLag..maxLag) {
            if (lag >= totalFrames) break
            var corr = 0.0
            val count = totalFrames - lag
            for (i in 0 until count) {
                corr += cleanOnset[i] * cleanOnset[i + lag]
            }
            if (count > 0) corr /= count

            val bpmAtLag = 6000.0 / lag
            val prior = exp(-ln(bpmAtLag / 120.0).pow(2.0) / 0.5)
            val weightedCorr = corr * prior

            sumAllCorr += corr
            corrCount++

            if (weightedCorr > bestCorr) {
                bestCorr = weightedCorr
                bestLag = lag
            }
        }

        val avgCorr = if (corrCount > 0) sumAllCorr / corrCount else 1e-5
        val confidence = if (avgCorr > 0.0) {
            (((bestCorr / avgCorr) - 1.0) / 3.0).coerceIn(0.0, 1.0)
        } else {
            0.0
        }

        val detectedBpm = 6000.0 / bestLag
        val beatTimestampsMs = mutableListOf<Int>()

        if (confidence >= MIN_CONFIDENCE) {
            val periodFrames = bestLag.toDouble()
            val dpScore = FloatArray(totalFrames)
            val backpointer = IntArray(totalFrames) { -1 }

            val minStep = max(1, (periodFrames * 0.5).roundToInt())
            val maxStep = max(minStep, (periodFrames * 1.5).roundToInt())

            for (i in 0 until totalFrames) {
                var maxScore = cleanOnset[i].toDouble()
                var bestPrev = -1

                val minPrev = max(0, i - maxStep)
                val maxPrev = i - minStep
                if (maxPrev >= minPrev) {
                    for (j in minPrev..maxPrev) {
                        val delta = (i - j).toDouble()
                        val penalty = 100.0 * ln(delta / periodFrames).pow(2.0)
                        val score = dpScore[j] + cleanOnset[i] - penalty
                        if (score > maxScore) {
                            maxScore = score
                            bestPrev = j
                        }
                    }
                }

                dpScore[i] = maxScore.toFloat()
                backpointer[i] = bestPrev
            }

            var bestEnd = 0
            var maxFinal = Double.NEGATIVE_INFINITY
            val tailStart = max(0, totalFrames - bestLag)
            for (i in tailStart until totalFrames) {
                if (dpScore[i] > maxFinal) {
                    maxFinal = dpScore[i].toDouble()
                    bestEnd = i
                }
            }

            val beatFrames = mutableListOf<Int>()
            var curr = bestEnd
            while (curr > 0) {
                beatFrames += curr
                curr = backpointer[curr]
            }
            beatFrames.sort()
            for (f in beatFrames) {
                beatTimestampsMs += f * 10
            }
        }

        return BeatTrackingResult(
            bpm = detectedBpm,
            confidence = confidence,
            beatTimestampsMs = beatTimestampsMs,
        )
    }
}
