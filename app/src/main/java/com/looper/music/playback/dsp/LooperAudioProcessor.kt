package com.looper.music.playback.dsp

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CopyOnWriteArrayList
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Snapshot of DSP parameters consumed lock-free on the audio rendering thread.
 */
data class ProcessorDspParams(
    val masterEnabled: Boolean = false,
    val monoEnabled: Boolean = false,
    val silenceTrimEnabled: Boolean = false,
    val silenceThresholdDb: Float = -50f,
    val crossfeedEnabled: Boolean = false,
    val crossfeedStrength: Float = 0.2f,
    val loudnormEnabled: Boolean = false,
    val loudnormTargetLufs: Float = -24f,
    val replayGainMode: Int = 0,
    val stereoWidthEnabled: Boolean = false,
    val stereoWidthFactor: Float = 2.5f,
    val speechEnabled: Boolean = false,
    val speechHighpassHz: Float = 150f,
    val speechLowpassHz: Float = 4000f,
    val lofiEnabled: Boolean = false,
    val reverbEnabled: Boolean = false,
    val surroundEnabled: Boolean = false,
) {
    val hasActivePcmEffects: Boolean
        get() = monoEnabled || (masterEnabled && (
            silenceTrimEnabled ||
                crossfeedEnabled ||
                (loudnormEnabled && replayGainMode == 0) ||
                stereoWidthEnabled ||
                speechEnabled ||
                lofiEnabled ||
                reverbEnabled ||
                surroundEnabled
            ))

    companion object {
        fun fromDspConfig(cfg: DspConfig, monoEnabled: Boolean): ProcessorDspParams =
            ProcessorDspParams(
                masterEnabled = cfg.enabled,
                monoEnabled = monoEnabled,
                silenceTrimEnabled = cfg.silenceTrimEnabled,
                silenceThresholdDb = cfg.silenceTrimThresholdDb.toFloat(),
                crossfeedEnabled = cfg.crossfeedEnabled,
                crossfeedStrength = cfg.crossfeedStrength.toFloat(),
                loudnormEnabled = cfg.loudnormEnabled,
                loudnormTargetLufs = cfg.loudnormTargetLufs.toFloat(),
                replayGainMode = cfg.replayGainMode,
                stereoWidthEnabled = cfg.stereoWidthEnabled,
                stereoWidthFactor = cfg.stereoWidthFactor.toFloat(),
                speechEnabled = cfg.speechFilterEnabled,
                speechHighpassHz = cfg.speechHighpassHz.toFloat(),
                speechLowpassHz = cfg.speechLowpassHz.toFloat(),
                lofiEnabled = cfg.lofiEnabled,
                reverbEnabled = cfg.reverbEnabled,
                surroundEnabled = cfg.surroundEnabled,
            )
    }
}

fun interface PcmTapListener {
    fun onPcmSamples(monoSamples: FloatArray, sampleRateHz: Int, channelCount: Int)
}

/**
 * Custom Media3 [BaseAudioProcessor] handling all PCM-stage DSP effects in Looper's
 * 48-slot pipeline plus a zero-permission PCM tap for [SpectrumProcessor]:
 * - Silence Trim gate (slots 19, 20)
 * - Bauer Crossfeed stereophonic-to-binaural filter (slots 21, 22)
 * - EBU R128 / sliding-RMS Loudnorm AGC (slots 28, 29 — mutually exclusive with ReplayGain)
 * - Stereo Width Mid/Side `M=(L+R)/2, S=(L-R)/2 * m` (slots 30, 31)
 * - Speech Enhancement 2nd-order Butterworth HPF + LPF (slots 38, 39, 40)
 * - Lo-Fi 8-bit bitcrusher + 4x sample-hold + 3000 Hz LPF (slot 41)
 * - Studio Room Reverb multi-tap Schroeder delay `40|60 ms`, `0.4|0.3` decay (slot 42)
 * - Virtual Surround Haas / phase-decorrelated widening (slot 43)
 * - Mono fold-down (`monoEnabled`)
 */
@UnstableApi
@Singleton
class LooperAudioProcessor @Inject constructor() : BaseAudioProcessor() {

    @Volatile
    private var params = ProcessorDspParams()

    private val pcmListeners = CopyOnWriteArrayList<PcmTapListener>()

    // Reusable tap scratch buffer (grown as needed, audio thread only).
    private var tapScratch = FloatArray(0)

    // --- State variables (audio thread only) ---
    private var configuredSampleRate = 48_000
    private var configuredChannels = 2

    // Silence trim gate
    private var silentFrameCount = 0
    private var gateMuted = false
    private var gateEnvelope = 1.0f

    // Bauer Crossfeed (BS2B)
    private var cfLpL = 0.0f
    private var cfLpR = 0.0f
    private var cfAlpha = 0.9f
    private var cfDelayL = FloatArray(32)
    private var cfDelayR = FloatArray(32)
    private var cfDelayIdx = 0
    private var cfDelaySamples = 12

    // Speech HPF + LPF / Lo-Fi LPF (2nd-order Butterworth biquads, L & R)
    private val hpf = StereoBiquad()
    private val lpf = StereoBiquad()
    private var lastHpfHz = -1f
    private var lastLpfHz = -1f

    // Lo-Fi bitcrusher + 4x sample-hold
    private var lofiHoldCounter = 0
    private var lofiHeldL = 0f
    private var lofiHeldR = 0f

    // Studio Room Reverb (Schroeder 40ms | 60ms multi-tap delay)
    private var revBuf40L = FloatArray(1)
    private var revBuf40R = FloatArray(1)
    private var revBuf60L = FloatArray(1)
    private var revBuf60R = FloatArray(1)
    private var revIdx40 = 0
    private var revIdx60 = 0

    // Virtual Surround (Haas ~12ms + 1st-order allpass phase decorrelation)
    private var surHaasBuf = FloatArray(1)
    private var surHaasIdx = 0
    private var surApXPrev = 0f
    private var surApYPrev = 0f

    // Loudnorm AGC (sliding RMS / EBU R128 approximation)
    private var lnRmsSq = 1e-4
    private var lnGainLinear = 1.0f

    fun updateParams(newParams: ProcessorDspParams) {
        params = newParams
    }

    fun addPcmTapListener(listener: PcmTapListener) {
        pcmListeners.addIfAbsent(listener)
    }

    fun removePcmTapListener(listener: PcmTapListener) {
        pcmListeners.remove(listener)
    }

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        val enc = inputAudioFormat.encoding
        if (enc != C.ENCODING_PCM_16BIT && enc != C.ENCODING_PCM_FLOAT) {
            return AudioFormat.NOT_SET
        }
        if (inputAudioFormat.channelCount < 1 || inputAudioFormat.sampleRate <= 0) {
            return AudioFormat.NOT_SET
        }
        if (configuredSampleRate != inputAudioFormat.sampleRate ||
            configuredChannels != inputAudioFormat.channelCount
        ) {
            configuredSampleRate = inputAudioFormat.sampleRate
            configuredChannels = inputAudioFormat.channelCount
            resetDspState(configuredSampleRate)
        }
        return inputAudioFormat
    }

    override fun onFlush() {
        resetDspState(configuredSampleRate)
    }

    override fun onReset() {
        resetDspState(configuredSampleRate)
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val p = params
        val hasTap = pcmListeners.isNotEmpty()
        val enc = inputAudioFormat.encoding
        val channels = inputAudioFormat.channelCount

        // Fast zero-DSP passthrough when nothing is enabled and nobody is tapping PCM.
        if (!p.hasActivePcmEffects && !hasTap) {
            val out = replaceOutputBuffer(remaining)
            out.put(inputBuffer)
            out.flip()
            return
        }

        val bytesPerSample = if (enc == C.ENCODING_PCM_FLOAT) 4 else 2
        val bytesPerFrame = bytesPerSample * channels
        if (bytesPerFrame <= 0) {
            inputBuffer.position(inputBuffer.limit())
            return
        }
        val frameCount = remaining / bytesPerFrame
        if (frameCount <= 0) {
            inputBuffer.position(inputBuffer.limit())
            return
        }

        // Only 1- or 2-channel PCM is transformed sample-by-sample; >2ch passes through with tap.
        if (channels > 2 || !p.hasActivePcmEffects) {
            val out = replaceOutputBuffer(remaining)
            if (hasTap) {
                emitTapFromInputBuffer(inputBuffer, enc, channels, frameCount)
            }
            out.put(inputBuffer)
            out.flip()
            return
        }

        updateFilterCoefficientsIfNeeded(p, configuredSampleRate)

        val out = replaceOutputBuffer(frameCount * bytesPerFrame)
        val isFloat = enc == C.ENCODING_PCM_FLOAT
        val fs = configuredSampleRate.toFloat()

        // Precompute per-buffer constants
        val silenceThreshLinear = if (p.masterEnabled && p.silenceTrimEnabled) {
            10.0.pow(p.silenceThresholdDb.coerceIn(-60f, -30f) / 20.0).toFloat()
        } else {
            0f
        }
        val silenceHoldFrames = (fs * 0.08f).roundToInt().coerceAtLeast(1)
        val gateStep = 1f / (fs * 0.005f).coerceAtLeast(1f)

        val cfEnabled = p.masterEnabled && p.crossfeedEnabled && channels == 2
        val cfStrength = p.crossfeedStrength.coerceIn(0f, 1f)
        val cfCrossGain = 0.15f + 0.35f * cfStrength
        val cfDirectGain = 1.0f - 0.15f * cfStrength

        val widthEnabled = p.masterEnabled && p.stereoWidthEnabled && channels == 2
        val widthFactor = p.stereoWidthFactor.coerceIn(-10f, 10f)

        val lofiOn = p.masterEnabled && p.lofiEnabled
        val speechOn = p.masterEnabled && p.speechEnabled
        val hpfOn = speechOn
        val lpfOn = lofiOn || speechOn

        val reverbOn = p.masterEnabled && p.reverbEnabled
        val surroundOn = p.masterEnabled && p.surroundEnabled && channels == 2
        val loudnormOn = p.masterEnabled && p.loudnormEnabled && p.replayGainMode == 0

        val lnTargetLinearDb = p.loudnormTargetLufs.coerceIn(-70f, -5f).toDouble()
        val lnRmsAlpha = (1.0 - exp(-1.0 / (fs * 1.2))).coerceIn(1e-5, 0.05)
        val lnGainAlpha = (1.0f - exp(-1.0f / (fs * 0.45f))).coerceIn(1e-5f, 0.05f)

        if (hasTap && tapScratch.size < frameCount) {
            tapScratch = FloatArray(frameCount)
        }
        var writtenFrames = 0

        // Read samples little-endian from ByteBuffer
        inputBuffer.order(ByteOrder.LITTLE_ENDIAN)
        out.order(ByteOrder.LITTLE_ENDIAN)

        for (frame in 0 until frameCount) {
            var l: Float
            var r: Float
            if (isFloat) {
                l = inputBuffer.float
                r = if (channels == 2) inputBuffer.float else l
            } else {
                l = inputBuffer.short / 32768.0f
                r = if (channels == 2) inputBuffer.short / 32768.0f else l
            }

            // 1. Silence Trim Gate (slots 19, 20)
            if (silenceThreshLinear > 0f) {
                val framePeak = max(abs(l), abs(r))
                if (framePeak < silenceThreshLinear) {
                    silentFrameCount++
                    if (silentFrameCount > silenceHoldFrames) {
                        gateMuted = true
                    }
                } else {
                    silentFrameCount = 0
                    gateMuted = false
                }
                if (gateMuted) {
                    gateEnvelope = max(0f, gateEnvelope - gateStep)
                    if (gateEnvelope <= 0.0001f) {
                        // Drop sustained silent frames completely.
                        continue
                    }
                } else {
                    gateEnvelope = min(1f, gateEnvelope + gateStep)
                }
                l *= gateEnvelope
                r *= gateEnvelope
            }

            // 2. Lo-Fi 8-bit bitcrusher + 4x sample-hold (slot 41)
            if (lofiOn) {
                if (lofiHoldCounter == 0) {
                    val levels = 128f // 8-bit signed (-128..127)
                    lofiHeldL = ((l * levels).roundToInt() / levels).coerceIn(-1f, 1f)
                    lofiHeldR = ((r * levels).roundToInt() / levels).coerceIn(-1f, 1f)
                }
                lofiHoldCounter = (lofiHoldCounter + 1) and 3 // 4x sample hold
                l = l * 0.5f + lofiHeldL * 0.5f
                r = r * 0.5f + lofiHeldR * 0.5f
            }

            // 3. Speech Enhancement HPF (slots 38, 39)
            if (hpfOn) {
                l = hpf.processL(l)
                if (channels == 2) r = hpf.processR(r) else r = l
            }

            // 4. Merged LPF for Lo-Fi (3000 Hz) or Speech (slot 40)
            if (lpfOn) {
                l = lpf.processL(l)
                if (channels == 2) r = lpf.processR(r) else r = l
            }

            // 5. Bauer Crossfeed (slots 21, 22)
            if (cfEnabled) {
                val delayedL = cfDelayL[cfDelayIdx]
                val delayedR = cfDelayR[cfDelayIdx]
                cfDelayL[cfDelayIdx] = l
                cfDelayR[cfDelayIdx] = r
                cfDelayIdx = (cfDelayIdx + 1) % cfDelaySamples

                cfLpL = delayedL * (1f - cfAlpha) + cfLpL * cfAlpha
                cfLpR = delayedR * (1f - cfAlpha) + cfLpR * cfAlpha

                val outL = l * cfDirectGain + cfLpR * cfCrossGain
                val outR = r * cfDirectGain + cfLpL * cfCrossGain
                l = outL
                r = outR
            }

            // 6. Stereo Width Mid/Side (slots 30, 31): M=(L+R)/2, S=(L-R)/2 * m
            if (widthEnabled) {
                val mid = (l + r) * 0.5f
                val side = (l - r) * 0.5f * widthFactor
                l = mid + side
                r = mid - side
            }

            // 7. Virtual Surround Haas + phase-decorrelated widening (slot 43)
            if (surroundOn) {
                val mid = (l + r) * 0.5f
                val side = (l - r) * 0.5f
                val haasDelayed = surHaasBuf[surHaasIdx]
                surHaasBuf[surHaasIdx] = side
                surHaasIdx = (surHaasIdx + 1) % surHaasBuf.size

                // 1st-order all-pass phase decorrelation on delayed side signal
                val apCoef = 0.65f
                val allpassed = -apCoef * haasDelayed + surApXPrev + apCoef * surApYPrev
                surApXPrev = haasDelayed
                surApYPrev = allpassed

                val wideSide = side * 1.35f + allpassed * 0.25f
                l = mid + wideSide
                r = mid - wideSide
            }

            // 8. Studio Room Reverb multi-tap Schroeder delay 40|60 ms, 0.4|0.3 decay (slot 42)
            if (reverbOn) {
                val inL = l * 0.8f
                val inR = r * 0.8f
                val tap40L = revBuf40L[revIdx40]
                val tap40R = revBuf40R[revIdx40]
                val tap60L = revBuf60L[revIdx60]
                val tap60R = revBuf60R[revIdx60]

                val wetL = tap40L * 0.4f + tap60L * 0.3f
                val wetR = tap40R * 0.4f + tap60R * 0.3f

                // Cross-coupled feedback keeps the room spacious without metallic ringing.
                revBuf40L[revIdx40] = (inL + tap40R * 0.35f).coerceIn(-2f, 2f)
                revBuf40R[revIdx40] = (inR + tap40L * 0.35f).coerceIn(-2f, 2f)
                revBuf60L[revIdx60] = (inL + tap60L * 0.28f).coerceIn(-2f, 2f)
                revBuf60R[revIdx60] = (inR + tap60R * 0.28f).coerceIn(-2f, 2f)

                revIdx40 = (revIdx40 + 1) % revBuf40L.size
                revIdx60 = (revIdx60 + 1) % revBuf60L.size

                l = inL + wetL * 0.5f
                r = inR + wetR * 0.5f
            }

            // 9. EBU R128 / sliding-RMS Loudnorm AGC (slots 28, 29)
            if (loudnormOn) {
                val monoPower = 0.5 * (l * l + r * r)
                lnRmsSq += (monoPower - lnRmsSq) * lnRmsAlpha
                val rmsDb = if (lnRmsSq > 1e-10) 10.0 * log10(lnRmsSq) else -100.0
                val targetGain = if (rmsDb > -70.0) {
                    val deltaDb = (lnTargetLinearDb - rmsDb).coerceIn(-24.0, 12.0)
                    10.0.pow(deltaDb / 20.0).toFloat()
                } else {
                    1.0f
                }
                lnGainLinear += (targetGain - lnGainLinear) * lnGainAlpha
                l *= lnGainLinear
                r *= lnGainLinear
                // -1.5 dBFS true-peak soft safety (0.841f)
                val tpLimit = 0.841f
                if (abs(l) > tpLimit) l = tpLimit * tanh(l / tpLimit)
                if (abs(r) > tpLimit) r = tpLimit * tanh(r / tpLimit)
            }

            // 10. Mono fold-down (`monoEnabled` — independent of master EQ)
            if (p.monoEnabled && channels == 2) {
                val mono = 0.5f * (l + r)
                l = mono
                r = mono
            }

            // Final clip protection
            l = l.coerceIn(-1f, 1f)
            r = r.coerceIn(-1f, 1f)

            if (hasTap) {
                tapScratch[writtenFrames] = if (channels == 2) 0.5f * (l + r) else l
            }
            writtenFrames++

            if (isFloat) {
                out.putFloat(l)
                if (channels == 2) out.putFloat(r)
            } else {
                out.putShort((l * 32767f).roundToInt().coerceIn(-32768, 32767).toShort())
                if (channels == 2) {
                    out.putShort((r * 32767f).roundToInt().coerceIn(-32768, 32767).toShort())
                }
            }
        }

        out.flip()

        if (hasTap && writtenFrames > 0) {
            val tapCopy = tapScratch.copyOf(writtenFrames)
            for (listener in pcmListeners) {
                listener.onPcmSamples(tapCopy, configuredSampleRate, channels)
            }
        }
    }

    private fun emitTapFromInputBuffer(
        inputBuffer: ByteBuffer,
        encoding: Int,
        channels: Int,
        frameCount: Int,
    ) {
        val dup = inputBuffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        val mono = FloatArray(frameCount)
        val isFloat = encoding == C.ENCODING_PCM_FLOAT
        for (f in 0 until frameCount) {
            var sum = 0f
            for (c in 0 until channels) {
                sum += if (isFloat) dup.float else (dup.short / 32768.0f)
            }
            mono[f] = sum / channels
        }
        for (listener in pcmListeners) {
            listener.onPcmSamples(mono, configuredSampleRate, channels)
        }
    }

    private fun updateFilterCoefficientsIfNeeded(p: ProcessorDspParams, sampleRate: Int) {
        val targetHpf = p.speechHighpassHz.coerceIn(100f, 300f)
        if (targetHpf != lastHpfHz) {
            lastHpfHz = targetHpf
            hpf.configureHighpass(targetHpf.toDouble(), sampleRate.toDouble())
        }
        val targetLpf = if (p.lofiEnabled) 3000f else p.speechLowpassHz.coerceIn(3000f, 6000f)
        if (targetLpf != lastLpfHz) {
            lastLpfHz = targetLpf
            lpf.configureLowpass(targetLpf.toDouble(), sampleRate.toDouble())
        }
    }

    private fun resetDspState(sampleRate: Int) {
        val fs = sampleRate.coerceAtLeast(8_000)

        silentFrameCount = 0
        gateMuted = false
        gateEnvelope = 1.0f

        // Bauer crossfeed: ~700 Hz LPF + ~260 us delay
        cfAlpha = exp(-2.0 * PI * 700.0 / fs).toFloat()
        cfDelaySamples = max(1, (0.00026 * fs).roundToInt())
        cfDelayL = FloatArray(cfDelaySamples)
        cfDelayR = FloatArray(cfDelaySamples)
        cfDelayIdx = 0
        cfLpL = 0f
        cfLpR = 0f

        hpf.reset()
        lpf.reset()
        lastHpfHz = -1f
        lastLpfHz = -1f

        lofiHoldCounter = 0
        lofiHeldL = 0f
        lofiHeldR = 0f

        // Studio room reverb: 40 ms and 60 ms buffers
        val len40 = max(1, (0.040 * fs).roundToInt())
        val len60 = max(1, (0.060 * fs).roundToInt())
        revBuf40L = FloatArray(len40)
        revBuf40R = FloatArray(len40)
        revBuf60L = FloatArray(len60)
        revBuf60R = FloatArray(len60)
        revIdx40 = 0
        revIdx60 = 0

        // Virtual surround Haas ~12 ms
        val lenHaas = max(1, (0.012 * fs).roundToInt())
        surHaasBuf = FloatArray(lenHaas)
        surHaasIdx = 0
        surApXPrev = 0f
        surApYPrev = 0f

        lnRmsSq = 1e-4
        lnGainLinear = 1.0f
    }

    private class StereoBiquad {
        private var b0 = 1f
        private var b1 = 0f
        private var b2 = 0f
        private var a1 = 0f
        private var a2 = 0f

        private var z1L = 0f
        private var z2L = 0f
        private var z1R = 0f
        private var z2R = 0f

        fun reset() {
            z1L = 0f
            z2L = 0f
            z1R = 0f
            z2R = 0f
        }

        fun configureHighpass(cutoffHz: Double, sampleRate: Double) {
            val w0 = 2.0 * PI * cutoffHz.coerceIn(20.0, sampleRate * 0.45) / sampleRate
            val cosW0 = cos(w0)
            val alpha = sin(w0) / sqrt(2.0) // Butterworth Q = 1/sqrt(2)
            val a0 = 1.0 + alpha
            b0 = ((1.0 + cosW0) * 0.5 / a0).toFloat()
            b1 = (-(1.0 + cosW0) / a0).toFloat()
            b2 = b0
            a1 = (-2.0 * cosW0 / a0).toFloat()
            a2 = ((1.0 - alpha) / a0).toFloat()
        }

        fun configureLowpass(cutoffHz: Double, sampleRate: Double) {
            val w0 = 2.0 * PI * cutoffHz.coerceIn(20.0, sampleRate * 0.45) / sampleRate
            val cosW0 = cos(w0)
            val alpha = sin(w0) / sqrt(2.0) // Butterworth Q = 1/sqrt(2)
            val a0 = 1.0 + alpha
            b0 = ((1.0 - cosW0) * 0.5 / a0).toFloat()
            b1 = ((1.0 - cosW0) / a0).toFloat()
            b2 = b0
            a1 = (-2.0 * cosW0 / a0).toFloat()
            a2 = ((1.0 - alpha) / a0).toFloat()
        }

        fun processL(x: Float): Float {
            val y = b0 * x + z1L
            z1L = b1 * x - a1 * y + z2L
            z2L = b2 * x - a2 * y
            return y
        }

        fun processR(x: Float): Float {
            val y = b0 * x + z1R
            z1R = b1 * x - a1 * y + z2R
            z2R = b2 * x - a2 * y
            return y
        }
    }
}
