package com.looper.music.playback.dsp

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.ArrayDeque
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Immutable 30fps spectrum + audio energy snapshot consumed by both
 * `ArtworkVisualizer` (5 modes) and `GradientAudioEnergy` (player shaders).
 */
data class SpectrumFrame(
    val bands: FloatArray = FloatArray(16),
    val bass: Float = 0f,
    val mid: Float = 0f,
    val high: Float = 0f,
    val energy: Float = 0f,
    val beat: Float = 0f,
    val presence: Float = 0f,
    val reveal: Float = 0f,
    val time: Float = 0f,
    // GradientAudioEnergy outputs (attack 0.28s, release 0.90s, avg 3.0s)
    val gradientBass: Float = 0f,
    val gradientMid: Float = 0f,
    val gradientHigh: Float = 0f,
    val gradientBassPulse: Float = 0f,
    val gradientEnergy: Float = 0f,
    val gradientSpeed: Float = 0f,
    val isPlaying: Boolean = false,
) {
    val settled: Boolean
        get() = presence < 0.01f &&
            bass < 0.005f &&
            energy < 0.005f &&
            beat < 0.005f &&
            reveal >= 0.99f &&
            bands.all { it < 0.005f }

    fun bandAt(u: Float): Float {
        if (bands.isEmpty()) return 0f
        val pos = u.coerceIn(0f, 1f) * (bands.size - 1)
        val lo = pos.toInt().coerceIn(0, bands.lastIndex)
        val hi = min(lo + 1, bands.lastIndex)
        val f = pos - lo
        return bands[lo] * (1f - f) + bands[hi] * f
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SpectrumFrame) return false
        return bands.contentEquals(other.bands) &&
            bass == other.bass &&
            mid == other.mid &&
            high == other.high &&
            energy == other.energy &&
            beat == other.beat &&
            presence == other.presence &&
            reveal == other.reveal &&
            time == other.time &&
            gradientBass == other.gradientBass &&
            gradientMid == other.gradientMid &&
            gradientHigh == other.gradientHigh &&
            gradientBassPulse == other.gradientBassPulse &&
            gradientEnergy == other.gradientEnergy &&
            gradientSpeed == other.gradientSpeed &&
            isPlaying == other.isPlaying
    }

    override fun hashCode(): Int {
        var result = bands.contentHashCode()
        result = 31 * result + bass.hashCode()
        result = 31 * result + mid.hashCode()
        result = 31 * result + high.hashCode()
        result = 31 * result + energy.hashCode()
        result = 31 * result + beat.hashCode()
        result = 31 * result + isPlaying.hashCode()
        return result
    }
}

/**
 * Zero-permission PCM FFT processor (2048-pt FFT -> 16 log-spaced bands `40 Hz..16 kHz`).
 *
 * Receives PCM frames directly from [LooperAudioProcessor] without requiring `RECORD_AUDIO`,
 * computes adaptive floor/peak normalization (`peakDecayTau=4s`, `floorRiseTau=3s`,
 * `minRange=0.12`, `absoluteShare=0.35`, attack `0.025s`, release `0.15s`, bass onset `beat`
 * `decayTau=0.25s`), delays frames by `syncMs` (`0..600 ms`), and emits [SpectrumFrame] at 30fps.
 */
@Singleton
class SpectrumProcessor @Inject constructor(
    private val audioProcessor: LooperAudioProcessor,
) {
    companion object {
        const val FFT_SIZE = 2048
        const val BAND_COUNT = 16
        const val LOW_HZ = 40.0
        const val HIGH_HZ = 16_000.0
        const val BASS_MAX_HZ = 180.0
        const val MID_MAX_HZ = 2_500.0

        // VisualizerLevels constants
        private const val BAND_ATTACK_TAU = 0.025
        private const val BAND_RELEASE_TAU = 0.15
        private const val BASS_ATTACK_TAU = 0.03
        private const val BASS_RELEASE_TAU = 0.18
        private const val ENERGY_ATTACK_TAU = 0.05
        private const val ENERGY_RELEASE_TAU = 0.30
        private const val BEAT_DECAY_TAU = 0.25
        private const val PRESENCE_TAU = 0.50
        private const val REVEAL_TAU = 0.35
        private const val PEAK_DECAY_TAU = 4.0
        private const val FLOOR_RISE_TAU = 3.0
        private const val MIN_RANGE = 0.12
        private const val ABSOLUTE_SHARE = 0.35

        // GradientAudioEnergy constants
        private const val GRAD_ATTACK_TAU = 0.28
        private const val GRAD_RELEASE_TAU = 0.90
        private const val GRAD_AVERAGE_TAU = 3.0
        private const val GRAD_SPEED_TAU = 0.80

        private const val TICK_INTERVAL_MS = 33L // ~30 fps
    }

    private data class TimestampedBands(
        val emitAtMs: Long,
        val rawBands: FloatArray,
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var tickJob: Job? = null

    private val _state = MutableStateFlow(SpectrumFrame())
    val state: StateFlow<SpectrumFrame> = _state.asStateFlow()

    // FFT scratch & window (protected by pcmLock)
    private val pcmLock = Any()
    private val ringBuffer = FloatArray(FFT_SIZE)
    private var ringWritePos = 0
    private var samplesAccumulated = 0
    private var lastSampleRate = 48_000
    private val hannWindow = FloatArray(FFT_SIZE) { i ->
        (0.5 * (1.0 - cos(2.0 * PI * i / (FFT_SIZE - 1)))).toFloat()
    }
    private val fftRe = DoubleArray(FFT_SIZE)
    private val fftIm = DoubleArray(FFT_SIZE)
    private val bitRev = IntArray(FFT_SIZE).apply {
        val bits = Integer.numberOfTrailingZeros(FFT_SIZE)
        for (i in 0 until FFT_SIZE) {
            this[i] = Integer.reverse(i) ushr (32 - bits)
        }
    }

    // Delay queue for syncMs (0..600ms)
    private val delayQueue = ArrayDeque<TimestampedBands>()

    @Volatile
    private var isPlaying = false

    @Volatile
    private var syncMs = 150

    // VisualizerLevels state
    private val bands = DoubleArray(BAND_COUNT)
    private val targets = DoubleArray(BAND_COUNT)
    private val floor = DoubleArray(BAND_COUNT)
    private val peak = DoubleArray(BAND_COUNT)
    private var primed = false
    private var bassTarget = 0.0
    private var midTarget = 0.0
    private var highTarget = 0.0
    private var energyTarget = 0.0
    private var prevBassRaw = 0.0
    private var onsetAverage = 0.0
    private var bassLevel = 0.0
    private var midLevel = 0.0
    private var highLevel = 0.0
    private var energyLevel = 0.0
    private var beatLevel = 0.0
    private var presenceLevel = 0.0
    private var revealLevel = 0.0
    private var timeSec = 0.0

    // GradientAudioEnergy state
    private var gradBassTarget = 0.0
    private var gradMidTarget = 0.0
    private var gradHighTarget = 0.0
    private var gradBass = 0.0
    private var gradMid = 0.0
    private var gradHigh = 0.0
    private var gradBassAverage = 0.0
    private var gradBassPulse = 0.0
    private var gradSpeed = 0.0

    private val tapListener = PcmTapListener { monoSamples, sampleRateHz, _ ->
        onPcmSamples(monoSamples, sampleRateHz)
    }

    init {
        audioProcessor.addPcmTapListener(tapListener)
        startTicker()
    }

    fun setPlaying(playing: Boolean) {
        isPlaying = playing
    }

    fun setSyncMs(syncOffsetMs: Int) {
        syncMs = syncOffsetMs.coerceIn(0, 600)
    }

    fun clear() {
        synchronized(pcmLock) {
            delayQueue.clear()
            ringBuffer.fill(0f)
            ringWritePos = 0
            samplesAccumulated = 0
        }
        bands.fill(0.0)
        targets.fill(0.0)
        primed = false
        bassTarget = 0.0
        midTarget = 0.0
        highTarget = 0.0
        energyTarget = 0.0
        prevBassRaw = 0.0
        onsetAverage = 0.0
        bassLevel = 0.0
        midLevel = 0.0
        highLevel = 0.0
        energyLevel = 0.0
        beatLevel = 0.0
        presenceLevel = 0.0
        revealLevel = 0.0
        gradBassTarget = 0.0
        gradMidTarget = 0.0
        gradHighTarget = 0.0
        gradBass = 0.0
        gradMid = 0.0
        gradHigh = 0.0
        gradBassAverage = 0.0
        gradBassPulse = 0.0
        gradSpeed = 0.0
        _state.value = SpectrumFrame(isPlaying = isPlaying)
    }

    fun release() {
        audioProcessor.removePcmTapListener(tapListener)
        tickJob?.cancel()
        tickJob = null
    }

    fun onPcmSamples(monoSamples: FloatArray, sampleRateHz: Int) {
        if (monoSamples.isEmpty() || sampleRateHz <= 0) return
        val hopStep = max(512, sampleRateHz / 30) // Compute FFT at ~30 Hz cadence

        synchronized(pcmLock) {
            lastSampleRate = sampleRateHz
            for (s in monoSamples) {
                ringBuffer[ringWritePos] = s
                ringWritePos = (ringWritePos + 1) % FFT_SIZE
                samplesAccumulated++
                if (samplesAccumulated >= hopStep) {
                    samplesAccumulated = 0
                    val rawBands = computeFftBands(sampleRateHz)
                    val emitAt = System.currentTimeMillis() + syncMs.toLong()
                    while (delayQueue.size > 64) {
                        delayQueue.removeFirst()
                    }
                    delayQueue.addLast(TimestampedBands(emitAt, rawBands))
                }
            }
        }
    }

    private fun startTicker() {
        tickJob?.cancel()
        tickJob = scope.launch {
            var lastWallMs = System.currentTimeMillis()
            while (isActive) {
                delay(TICK_INTERVAL_MS)
                val now = System.currentTimeMillis()
                val dt = ((now - lastWallMs).coerceIn(1L, 100L)) / 1000.0
                lastWallMs = now

                // Skip heavy updates when no subscribers and settled.
                val hasObservers = _state.subscriptionCount.value > 0
                if (!hasObservers && !isPlaying && _state.value.settled) {
                    continue
                }

                var dueFrame: FloatArray? = null
                synchronized(pcmLock) {
                    while (delayQueue.isNotEmpty() && delayQueue.peekFirst().emitAtMs <= now) {
                        dueFrame = delayQueue.removeFirst().rawBands
                    }
                }

                if (dueFrame != null && isPlaying) {
                    ingestRawBands(dueFrame!!, dt)
                }

                stepEnvelope(dt, isPlaying)

                _state.value = SpectrumFrame(
                    bands = FloatArray(BAND_COUNT) { bands[it].toFloat().coerceIn(0f, 1f) },
                    bass = bassLevel.toFloat().coerceIn(0f, 1f),
                    mid = midLevel.toFloat().coerceIn(0f, 1f),
                    high = highLevel.toFloat().coerceIn(0f, 1f),
                    energy = energyLevel.toFloat().coerceIn(0f, 1f),
                    beat = beatLevel.toFloat().coerceIn(0f, 1f),
                    presence = presenceLevel.toFloat().coerceIn(0f, 1f),
                    reveal = revealLevel.toFloat().coerceIn(0f, 1f),
                    time = timeSec.toFloat(),
                    gradientBass = gradBass.toFloat().coerceIn(0f, 1f),
                    gradientMid = gradMid.toFloat().coerceIn(0f, 1f),
                    gradientHigh = gradHigh.toFloat().coerceIn(0f, 1f),
                    gradientBassPulse = gradBassPulse.toFloat().coerceIn(0f, 1f),
                    gradientEnergy = (gradBass * 0.45 + gradMid * 0.35 + gradHigh * 0.20).toFloat().coerceIn(0f, 1f),
                    gradientSpeed = gradSpeed.toFloat().coerceIn(0f, 1f),
                    isPlaying = isPlaying,
                )
            }
        }
    }

    private fun computeFftBands(sampleRateHz: Int): FloatArray {
        // Fill real/imag in bit-reversed order with Hann window
        for (i in 0 until FFT_SIZE) {
            val srcIdx = (ringWritePos + i) % FFT_SIZE
            val windowed = ringBuffer[srcIdx] * hannWindow[i]
            val rev = bitRev[i]
            fftRe[rev] = windowed.toDouble()
            fftIm[rev] = 0.0
        }

        // In-place Cooley-Tukey Radix-2 FFT
        var len = 2
        while (len <= FFT_SIZE) {
            val half = len ushr 1
            val angleStep = -2.0 * PI / len
            val wStepRe = cos(angleStep)
            val wStepIm = sin(angleStep)
            var i = 0
            while (i < FFT_SIZE) {
                var wRe = 1.0
                var wIm = 0.0
                for (j in 0 until half) {
                    val uRe = fftRe[i + j]
                    val uIm = fftIm[i + j]
                    val idxV = i + j + half
                    val vRe = fftRe[idxV] * wRe - fftIm[idxV] * wIm
                    val vIm = fftRe[idxV] * wIm + fftIm[idxV] * wRe
                    fftRe[i + j] = uRe + vRe
                    fftIm[i + j] = uIm + vIm
                    fftRe[idxV] = uRe - vRe
                    fftIm[idxV] = uIm - vIm
                    val nextWRe = wRe * wStepRe - wIm * wStepIm
                    wIm = wRe * wStepIm + wIm * wStepRe
                    wRe = nextWRe
                }
                i += len
            }
            len = len shl 1
        }

        val out = FloatArray(BAND_COUNT)
        val binHz = sampleRateHz.toDouble() / FFT_SIZE
        val maxBin = FFT_SIZE / 2 - 1
        val ratio = (HIGH_HZ / LOW_HZ).pow(1.0 / BAND_COUNT)
        val invNorm = 2.0 / FFT_SIZE
        var edgeLow = LOW_HZ

        for (b in 0 until BAND_COUNT) {
            val edgeHigh = edgeLow * ratio
            val startBin = max(1, (edgeLow / binHz).toInt()).coerceAtMost(maxBin)
            val endBin = max(startBin, (edgeHigh / binHz).toInt()).coerceAtMost(maxBin)
            var magSumSq = 0.0
            var binCount = 0
            for (k in startBin..endBin) {
                val re = fftRe[k] * invNorm
                val im = fftIm[k] * invNorm
                magSumSq += re * re + im * im
                binCount++
            }
            val rmsMag = if (binCount > 0) sqrt(magSumSq / binCount) else 0.0
            val db = 20.0 * log10(max(rmsMag, 1e-6))
            // Map [-68 dB .. -4 dB] -> [0 .. 1]
            out[b] = ((db + 68.0) / 64.0).coerceIn(0.0, 1.0).toFloat()
            edgeLow = edgeHigh
        }
        return out
    }

    private fun ingestRawBands(input: FloatArray, dt: Double) {
        val peakK = k(dt, PEAK_DECAY_TAU)
        val floorK = k(dt, FLOOR_RISE_TAU)
        var sum = 0.0

        for (i in 0 until BAND_COUNT) {
            val v = input[i].toDouble()
            if (!primed) {
                floor[i] = v
                peak[i] = v
            }
            peak[i] = if (v > peak[i]) v else peak[i] + (v - peak[i]) * peakK
            floor[i] = if (v < floor[i]) v else floor[i] + (v - floor[i]) * floorK
            val range = max(peak[i] - floor[i], MIN_RANGE)
            val moving = ((v - floor[i]) / range).coerceIn(0.0, 1.0)
            val tilt = 1.0 + 0.8 * (i.toDouble() / (BAND_COUNT - 1))
            val absolute = (v * tilt).coerceIn(0.0, 1.0)
            targets[i] = ABSOLUTE_SHARE * absolute + (1.0 - ABSOLUTE_SHARE) * moving
            sum += targets[i]
        }
        primed = true
        energyTarget = sum / BAND_COUNT

        // Band frequency splits for VisualizerLevels & GradientAudioEnergy
        val ratio = (HIGH_HZ / LOW_HZ).pow(1.0 / BAND_COUNT)
        var edge = LOW_HZ
        var bassSum = 0.0
        var bassCount = 0
        var midSum = 0.0
        var midCount = 0
        var highSum = 0.0
        var highCount = 0

        var gBassSum = 0.0
        var gMidSum = 0.0
        var gHighSum = 0.0

        for (i in 0 until BAND_COUNT) {
            val center = edge * sqrt(ratio)
            edge *= ratio
            val tVal = targets[i]
            val rawVal = input[i].toDouble()
            when {
                center < BASS_MAX_HZ -> {
                    bassSum += tVal
                    gBassSum += rawVal
                    bassCount++
                }
                center < MID_MAX_HZ -> {
                    midSum += tVal
                    gMidSum += rawVal
                    midCount++
                }
                else -> {
                    highSum += tVal
                    gHighSum += rawVal
                    highCount++
                }
            }
        }

        val bassRaw = if (bassCount == 0) targets[0] else bassSum / bassCount
        bassTarget = bassRaw
        midTarget = if (midCount == 0) 0.0 else midSum / midCount
        highTarget = if (highCount == 0) 0.0 else highSum / highCount

        gradBassTarget = if (bassCount == 0) 0.0 else gBassSum / bassCount
        gradMidTarget = if (midCount == 0) 0.0 else gMidSum / midCount
        gradHighTarget = if (highCount == 0) 0.0 else gHighSum / highCount

        // Bass onset envelope
        val onset = max(0.0, bassRaw - prevBassRaw)
        prevBassRaw = bassRaw
        val strength = ((onset - onsetAverage * 1.2) / max(onsetAverage * 2.0, 0.08)).coerceIn(0.0, 1.0)
        onsetAverage += (onset - onsetAverage) * k(dt, 1.5)
        if (strength > beatLevel) beatLevel = strength
    }

    private fun stepEnvelope(dt: Double, playing: Boolean) {
        if (dt <= 0.0) return
        if (!playing) {
            targets.fill(0.0)
            bassTarget = 0.0
            midTarget = 0.0
            highTarget = 0.0
            energyTarget = 0.0
            gradBassTarget = 0.0
            gradMidTarget = 0.0
            gradHighTarget = 0.0
        }

        for (i in 0 until BAND_COUNT) {
            bands[i] = ease(bands[i], targets[i], dt, BAND_ATTACK_TAU, BAND_RELEASE_TAU)
        }
        bassLevel = ease(bassLevel, bassTarget, dt, BASS_ATTACK_TAU, BASS_RELEASE_TAU)
        midLevel = ease(midLevel, midTarget, dt, BAND_ATTACK_TAU, BAND_RELEASE_TAU)
        highLevel = ease(highLevel, highTarget, dt, BAND_ATTACK_TAU, BAND_RELEASE_TAU)
        energyLevel = ease(energyLevel, energyTarget, dt, ENERGY_ATTACK_TAU, ENERGY_RELEASE_TAU)
        beatLevel *= exp(-dt / BEAT_DECAY_TAU)
        presenceLevel += ((if (playing) 1.0 else 0.0) - presenceLevel) * k(dt, PRESENCE_TAU)
        revealLevel += (1.0 - revealLevel) * k(dt, REVEAL_TAU)
        timeSec += dt * presenceLevel

        // GradientAudioEnergy stepping
        gradBass = ease(gradBass, gradBassTarget, dt, GRAD_ATTACK_TAU, GRAD_RELEASE_TAU)
        gradMid = ease(gradMid, gradMidTarget, dt, GRAD_ATTACK_TAU, GRAD_RELEASE_TAU)
        gradHigh = ease(gradHigh, gradHighTarget, dt, GRAD_ATTACK_TAU, GRAD_RELEASE_TAU)
        gradBassAverage += (gradBass - gradBassAverage) * k(dt, GRAD_AVERAGE_TAU)
        val pulseTarget = ((gradBass - gradBassAverage) * 2.5).coerceIn(0.0, 1.0)
        gradBassPulse = ease(gradBassPulse, pulseTarget, dt, GRAD_ATTACK_TAU, GRAD_RELEASE_TAU)
        gradSpeed += ((if (playing) 1.0 else 0.0) - gradSpeed) * k(dt, GRAD_SPEED_TAU)
    }

    private fun k(dt: Double, tau: Double): Double = 1.0 - exp(-dt / tau)

    private fun ease(current: Double, target: Double, dt: Double, attack: Double, release: Double): Double {
        val tau = if (target > current) attack else release
        return current + (target - current) * k(dt, tau)
    }
}
