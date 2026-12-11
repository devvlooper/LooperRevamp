package com.looper.music.ui.player

import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * 1:1 port of `VisualizerLevels` (`lib/ui/widgets/player/artwork_visualizer/visualizer_levels.dart`).
 * Turns raw spectrum frames into rhythmic levels, adaptive per-band range, beat envelope, and presence.
 */
class VisualizerLevels(bandCount: Int = 16) {
    companion object {
        const val BASS_MAX_HZ = 180.0
        private const val BAND_ATTACK_TAU = 0.025
        private const val BAND_RELEASE_TAU = 0.15
        private const val BASS_ATTACK_TAU = 0.03
        private const val BASS_RELEASE_TAU = 0.18
        private const val ENERGY_ATTACK_TAU = 0.05
        private const val ENERGY_RELEASE_TAU = 0.3
        private const val BEAT_DECAY_TAU = 0.25
        private const val PRESENCE_TAU = 0.5
        private const val REVEAL_TAU = 0.35
        private const val PEAK_DECAY_TAU = 4.0
        private const val FLOOR_RISE_TAU = 3.0
        private const val MIN_RANGE = 0.12
        private const val ABSOLUTE_SHARE = 0.35

        private fun k(dt: Double, tau: Double): Double = 1.0 - exp(-dt / tau)

        private fun ease(
            current: Double,
            target: Double,
            dt: Double,
            attack: Double,
            release: Double,
        ): Double = current + (target - current) * k(dt, if (target > current) attack else release)
    }

    val bands: FloatArray = FloatArray(bandCount)
    private val targets: FloatArray = FloatArray(bandCount)
    private val floor: FloatArray = FloatArray(bandCount)
    private val peak: FloatArray = FloatArray(bandCount)
    private var primed: Boolean = false

    private var bassTarget: Double = 0.0
    private var energyTarget: Double = 0.0
    private var prevBassRaw: Double = 0.0
    private var onsetAverage: Double = 0.0

    var bass: Double = 0.0
        private set
    var energy: Double = 0.0
        private set
    var beat: Double = 0.0
        private set
    var presence: Double = 0.0
        private set
    var reveal: Double = 0.0
        private set
    var time: Double = 0.0
        private set

    fun addFrame(
        input: FloatArray,
        lowHz: Double,
        highHz: Double,
        dt: Double = 0.05,
    ) {
        val m = input.size
        val n = bands.size
        if (m == 0 || n == 0) return
        val peakK = k(dt, PEAK_DECAY_TAU)
        val floorK = k(dt, FLOOR_RISE_TAU)
        var sum = 0.0
        for (i in 0 until n) {
            val pos = if (n == 1) 0.0 else i.toDouble() * (m - 1) / (n - 1)
            val lo = floor(pos).toInt()
            val hi = min(lo + 1, m - 1)
            val f = pos - lo
            val v = input[lo] * (1.0 - f) + input[hi] * f
            if (!primed) {
                floor[i] = v.toFloat()
                peak[i] = v.toFloat()
            }
            peak[i] = (if (v > peak[i]) v else peak[i] + (v - peak[i]) * peakK).toFloat()
            floor[i] = (if (v < floor[i]) v else floor[i] + (v - floor[i]) * floorK).toFloat()
            val range = max((peak[i] - floor[i]).toDouble(), MIN_RANGE)
            val moving = ((v - floor[i]) / range).coerceIn(0.0, 1.0)
            val tilt = 1.0 + 0.8 * (if (n == 1) 0.0 else i.toDouble() / (n - 1))
            val absolute = (v * tilt).coerceIn(0.0, 1.0)
            targets[i] = (ABSOLUTE_SHARE * absolute + (1.0 - ABSOLUTE_SHARE) * moving).toFloat()
            sum += targets[i]
        }
        primed = true
        energyTarget = sum / n

        var bassSum = 0.0
        var bassCount = 0
        if (lowHz > 0 && highHz > lowHz) {
            val ratio = (highHz / lowHz).pow(1.0 / n)
            var edge = lowHz
            for (i in 0 until n) {
                val center = edge * sqrt(ratio)
                edge *= ratio
                if (center >= BASS_MAX_HZ) break
                bassSum += targets[i]
                bassCount++
            }
        }
        val bassRaw = if (bassCount == 0) targets[0].toDouble() else bassSum / bassCount
        bassTarget = bassRaw

        val onset = max(0.0, bassRaw - prevBassRaw)
        prevBassRaw = bassRaw
        val strength = ((onset - onsetAverage * 1.2) / max(onsetAverage * 2.0, 0.08)).coerceIn(0.0, 1.0)
        onsetAverage += (onset - onsetAverage) * k(dt, 1.5)
        if (strength > beat) beat = strength
    }

    fun step(dt: Double, playing: Boolean) {
        if (dt <= 0) return
        if (!playing) {
            targets.fill(0f)
            bassTarget = 0.0
            energyTarget = 0.0
        }
        for (i in bands.indices) {
            bands[i] = ease(
                bands[i].toDouble(),
                targets[i].toDouble(),
                dt,
                BAND_ATTACK_TAU,
                BAND_RELEASE_TAU,
            ).toFloat()
        }
        bass = ease(bass, bassTarget, dt, BASS_ATTACK_TAU, BASS_RELEASE_TAU)
        energy = ease(energy, energyTarget, dt, ENERGY_ATTACK_TAU, ENERGY_RELEASE_TAU)
        beat *= exp(-dt / BEAT_DECAY_TAU)
        presence += ((if (playing) 1.0 else 0.0) - presence) * k(dt, PRESENCE_TAU)
        reveal += (1.0 - reveal) * k(dt, REVEAL_TAU)
        time += dt * presence
    }

    fun bandAt(u: Double): Double {
        val n = bands.size
        if (n == 0) return 0.0
        val pos = u.coerceIn(0.0, 1.0) * (n - 1)
        val lo = floor(pos).toInt()
        val hi = min(lo + 1, n - 1)
        val f = pos - lo
        return bands[lo] * (1.0 - f) + bands[hi] * f
    }

    val settled: Boolean
        get() {
            if (presence >= 0.01 || bass >= 0.005 || energy >= 0.005) return false
            if (beat >= 0.005 || reveal < 0.99) return false
            return bands.none { it >= 0.005f }
        }

    fun clear() {
        bands.fill(0f)
        targets.fill(0f)
        primed = false
        bassTarget = 0.0
        energyTarget = 0.0
        prevBassRaw = 0.0
        onsetAverage = 0.0
        bass = 0.0
        energy = 0.0
        beat = 0.0
        presence = 0.0
        reveal = 0.0
    }
}
