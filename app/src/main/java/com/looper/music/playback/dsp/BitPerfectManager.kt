package com.looper.music.playback.dsp

import com.looper.music.core.preferences.AppJsonStore
import kotlinx.serialization.Serializable
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

@Serializable
data class AudioBlocker(
    val key: String,
    val name: String,
    val summary: String = "",
)

@Serializable
data class BitPerfectBackup(
    val blockers: List<AudioBlocker> = emptyList(),
    val eqEnabled: Boolean = false,
    val bands0To17: List<Double>? = null,
    val preampDb: Double? = null,
    val bassBoostDb: Double? = null,
    val trebleBoostDb: Double? = null,
    val shelvingEnabled: Boolean? = null,
    val compressorEnabled: Boolean? = null,
    val loudnormEnabled: Boolean? = null,
    val crossfeedEnabled: Boolean? = null,
    val stereoWidthEnabled: Boolean? = null,
    val silenceTrimEnabled: Boolean? = null,
    val lofiEnabled: Boolean? = null,
    val speechFilterEnabled: Boolean? = null,
    val reverbEnabled: Boolean? = null,
    val surroundEnabled: Boolean? = null,
    val monoEnabled: Boolean = false,
    val autoEqEnabled: Boolean = false,
    val replayGainMode: Int = 0,
    val pitch: Double = 1.0,
    val tempo: Double = 1.0,
    val pitchTempoEnabled: Boolean = true,
    val crossfadeEnabled: Boolean = false,
    val customFilterString: String = "",
)

/**
 * Audits all active DSP blockers and provides 1-tap `bypassAllForBitPerfect()` /
 * `restoreFromBackup()` backed by `AppJsonStore("bitperfect_blockers_backup_v1")`
 * (100% parity with `bit_perfect_manager.dart`).
 */
@Singleton
class BitPerfectManager @Inject constructor(
    private val jsonStore: AppJsonStore,
    private val equalizerEngine: EqualizerEngine,
) {
    companion object {
        const val BACKUP_KEY = "bitperfect_blockers_backup_v1"

        fun getActiveBlockers(
            dspConfig: DspConfig,
            audioLab: AudioLabSettings,
            crossfadeActive: Boolean,
            onlineLoudnessGainDb: Double = 0.0,
        ): List<AudioBlocker> {
            val blockers = mutableListOf<AudioBlocker>()

            if (dspConfig.enabled) {
                blockers += AudioBlocker("eq_enabled", "Equalizer Enabled", "On")
                if ((0 until 18).any { abs(dspConfig.bandGain(it)) > 0.01 }) {
                    blockers += AudioBlocker("eq_bands", "Equalizer Bands Non-Flat")
                }
                if (abs(dspConfig.preampDb) > 0.01) {
                    blockers += AudioBlocker(
                        key = "eq_preamp",
                        name = "Preamp (${String.format(Locale.US, "%.1f", dspConfig.preampDb)} dB)",
                        summary = "${dspConfig.preampDb} dB",
                    )
                }
                if (dspConfig.toneShelvingEnabled &&
                    (abs(dspConfig.bassBoostDb) > 0.01 || abs(dspConfig.trebleBoostDb) > 0.01)
                ) {
                    blockers += AudioBlocker(
                        key = "eq_shelving",
                        name = "Bass/Treble Tone Shelving",
                        summary = "${dspConfig.bassBoostDb}/${dspConfig.trebleBoostDb} dB",
                    )
                }
                if (dspConfig.compressorEnabled) {
                    blockers += AudioBlocker("eq_compressor", "Dynamic Range Compressor")
                }
                if (dspConfig.loudnormEnabled) {
                    blockers += AudioBlocker("eq_loudnorm", "Loudness Normalization")
                }
                if (dspConfig.crossfeedEnabled) {
                    blockers += AudioBlocker("eq_crossfeed", "Headphone Crossfeed")
                }
                if (dspConfig.stereoWidthEnabled) {
                    blockers += AudioBlocker("eq_width", "Stereo Widening")
                }
                if (dspConfig.silenceTrimEnabled) {
                    blockers += AudioBlocker("eq_trim", "Silence Trimming")
                }
                if (dspConfig.lofiEnabled) {
                    blockers += AudioBlocker("eq_lofi", "Lo-Fi Effect")
                }
                if (dspConfig.speechFilterEnabled) {
                    blockers += AudioBlocker("eq_speech", "Speech Enhancement Filter")
                }
                if (dspConfig.reverbEnabled) {
                    blockers += AudioBlocker("eq_reverb", "Studio Room Reverb")
                }
                if (dspConfig.surroundEnabled) {
                    blockers += AudioBlocker("eq_surround", "Virtual Surround Sound")
                }
            }

            if (audioLab.monoEnabled) {
                blockers += AudioBlocker("mono", "Mono Audio Downmix")
            }
            if (audioLab.autoEqEnabled) {
                blockers += AudioBlocker("auto_eq", "AutoEQ Headphone Correction")
            }
            if (dspConfig.replayGainMode != 0 || abs(onlineLoudnessGainDb) > 0.01) {
                blockers += AudioBlocker(
                    key = "replay_gain",
                    name = "Volume Normalization / ReplayGain",
                    summary = "mode=${dspConfig.replayGainMode}",
                )
            }
            if (abs(dspConfig.tempo - 1.0f) > 0.001f) {
                blockers += AudioBlocker(
                    key = "speed",
                    name = "Playback Speed (${String.format(Locale.US, "%.2f", dspConfig.tempo)}×)",
                )
            }
            if (abs(dspConfig.pitch - 1.0f) > 0.001f) {
                blockers += AudioBlocker(
                    key = "pitch",
                    name = "Pitch Shift (${String.format(Locale.US, "%.2f", dspConfig.pitch)}×)",
                )
            }
            if (crossfadeActive) {
                blockers += AudioBlocker("crossfade", "Crossmix / Crossfade Transition")
            }
            if (audioLab.customFilterString.isNotBlank()) {
                blockers += AudioBlocker("custom_filter", "Custom Filter String", audioLab.customFilterString)
            }

            return blockers
        }

        fun isBitPerfect(
            exclusiveMode: Boolean,
            activeBlockers: List<AudioBlocker>,
            sourceRate: Int?,
            outRate: Int?,
            sourceFormat: String?,
            outFormat: String?,
            sourceChannels: Int?,
            outChannels: Int?,
        ): Boolean {
            if (!exclusiveMode) return false
            if (activeBlockers.isNotEmpty()) return false
            if (sourceRate != null && outRate != null && sourceRate != outRate) return false
            if (!sourceFormat.isNullOrEmpty() &&
                !outFormat.isNullOrEmpty() &&
                !sourceFormat.equals(outFormat, ignoreCase = true)
            ) {
                return false
            }
            if (sourceChannels != null && outChannels != null && sourceChannels != outChannels) return false
            return true
        }
    }

    fun getActiveBlockers(
        crossfadeActive: Boolean = false,
        onlineLoudnessGainDb: Double = 0.0,
    ): List<AudioBlocker> {
        val s = equalizerEngine.state.value
        return getActiveBlockers(
            dspConfig = s.dspConfig,
            audioLab = s.audioLab,
            crossfadeActive = crossfadeActive,
            onlineLoudnessGainDb = onlineLoudnessGainDb,
        )
    }

    suspend fun hasBackup(): Boolean {
        val b = loadBackup() ?: return false
        return b.blockers.isNotEmpty()
    }

    suspend fun loadBackup(): BitPerfectBackup? =
        jsonStore.getJson<BitPerfectBackup>(BACKUP_KEY)?.takeIf { it.blockers.isNotEmpty() }

    /**
     * Snapshots all active blockers to `AppJsonStore("bitperfect_blockers_backup_v1")` and
     * bypasses all DSP stages (EQ, Mono, AutoEQ, ReplayGain, Pitch/Tempo, Custom Filter).
     * If [onDisableCrossfade] is supplied, disables active crossfade too.
     */
    suspend fun bypassAllForBitPerfect(
        crossfadeActive: Boolean = false,
        onlineLoudnessGainDb: Double = 0.0,
        onDisableCrossfade: (suspend () -> Unit)? = null,
    ): BitPerfectBackup {
        val snap = equalizerEngine.state.value
        val cfg = snap.dspConfig
        val lab = snap.audioLab
        val blockers = getActiveBlockers(cfg, lab, crossfadeActive, onlineLoudnessGainDb)

        val backup = BitPerfectBackup(
            blockers = blockers,
            eqEnabled = cfg.enabled,
            bands0To17 = (0 until 18).map { cfg.bandGain(it) },
            preampDb = cfg.preampDb,
            bassBoostDb = cfg.bassBoostDb,
            trebleBoostDb = cfg.trebleBoostDb,
            shelvingEnabled = cfg.toneShelvingEnabled,
            compressorEnabled = cfg.compressorEnabled,
            loudnormEnabled = cfg.loudnormEnabled,
            crossfeedEnabled = cfg.crossfeedEnabled,
            stereoWidthEnabled = cfg.stereoWidthEnabled,
            silenceTrimEnabled = cfg.silenceTrimEnabled,
            lofiEnabled = cfg.lofiEnabled,
            speechFilterEnabled = cfg.speechFilterEnabled,
            reverbEnabled = cfg.reverbEnabled,
            surroundEnabled = cfg.surroundEnabled,
            monoEnabled = lab.monoEnabled,
            autoEqEnabled = lab.autoEqEnabled,
            replayGainMode = cfg.replayGainMode,
            pitch = cfg.gains.getOrElse(EqSlot.PITCH) { 1.0 },
            tempo = cfg.gains.getOrElse(EqSlot.TEMPO) { 1.0 },
            pitchTempoEnabled = cfg.pitchTempoEnabled,
            crossfadeEnabled = crossfadeActive,
            customFilterString = lab.customFilterString,
        )
        jsonStore.putJson(BACKUP_KEY, backup)

        // Bypass all blockers cleanly
        if (cfg.enabled) equalizerEngine.toggleEqualizer(false)
        if (lab.monoEnabled) equalizerEngine.setMonoEnabled(false)
        if (lab.autoEqEnabled) equalizerEngine.setAutoEqEnabled(false)
        if (lab.customFilterString.isNotBlank()) equalizerEngine.setCustomFilterString("")

        val resetSlots = mutableMapOf<Int, Double>()
        if (cfg.replayGainMode != 0) resetSlots[EqSlot.REPLAYGAIN_MODE] = 0.0
        if (abs(cfg.pitch - 1.0f) > 0.001f) resetSlots[EqSlot.PITCH] = 1.0
        if (abs(cfg.tempo - 1.0f) > 0.001f) resetSlots[EqSlot.TEMPO] = 1.0
        if (resetSlots.isNotEmpty()) equalizerEngine.setMultipleBands(resetSlots)

        if (crossfadeActive) {
            onDisableCrossfade?.invoke()
        }
        return backup
    }

    /**
     * Restores all DSP blockers from the snapshot stored in `bitperfect_blockers_backup_v1`
     * and clears the backup.
     */
    suspend fun restoreFromBackup(
        onRestoreCrossfade: (suspend (Boolean) -> Unit)? = null,
    ): Boolean {
        val backup = loadBackup() ?: return false

        val restoreSlots = mutableMapOf<Int, Double>()
        backup.bands0To17?.forEachIndexed { idx, value ->
            if (idx in 0 until 18) restoreSlots[idx] = value
        }
        backup.preampDb?.let { restoreSlots[EqSlot.PREAMP] = it }
        backup.bassBoostDb?.let { restoreSlots[EqSlot.BASS_BOOST_DB] = it }
        backup.trebleBoostDb?.let { restoreSlots[EqSlot.TREBLE_BOOST_DB] = it }
        backup.shelvingEnabled?.let { restoreSlots[EqSlot.TONE_SHELVING_ENABLED] = if (it) 1.0 else 0.0 }
        backup.compressorEnabled?.let { restoreSlots[EqSlot.COMPRESSOR_ENABLED] = if (it) 1.0 else 0.0 }
        backup.loudnormEnabled?.let { restoreSlots[EqSlot.LOUDNORM_ENABLED] = if (it) 1.0 else 0.0 }
        backup.crossfeedEnabled?.let { restoreSlots[EqSlot.CROSSFEED_ENABLED] = if (it) 1.0 else 0.0 }
        backup.stereoWidthEnabled?.let { restoreSlots[EqSlot.STEREO_WIDTH_ENABLED] = if (it) 1.0 else 0.0 }
        backup.silenceTrimEnabled?.let { restoreSlots[EqSlot.SILENCE_TRIM_ENABLED] = if (it) 1.0 else 0.0 }
        backup.lofiEnabled?.let { restoreSlots[EqSlot.LOFI_ENABLED] = if (it) 1.0 else 0.0 }
        backup.speechFilterEnabled?.let { restoreSlots[EqSlot.SPEECH_ENABLED] = if (it) 1.0 else 0.0 }
        backup.reverbEnabled?.let { restoreSlots[EqSlot.REVERB_ENABLED] = if (it) 1.0 else 0.0 }
        backup.surroundEnabled?.let { restoreSlots[EqSlot.SURROUND_ENABLED] = if (it) 1.0 else 0.0 }
        restoreSlots[EqSlot.REPLAYGAIN_MODE] = backup.replayGainMode.toDouble()
        restoreSlots[EqSlot.PITCH] = backup.pitch
        restoreSlots[EqSlot.TEMPO] = backup.tempo
        restoreSlots[EqSlot.PITCH_TEMPO_ENABLED] = if (backup.pitchTempoEnabled) 1.0 else 0.0

        if (restoreSlots.isNotEmpty()) {
            equalizerEngine.setMultipleBands(restoreSlots)
        }
        if (backup.eqEnabled) equalizerEngine.toggleEqualizer(true)
        if (backup.monoEnabled) equalizerEngine.setMonoEnabled(true)
        if (backup.autoEqEnabled) equalizerEngine.setAutoEqEnabled(true)
        if (backup.customFilterString.isNotBlank()) equalizerEngine.setCustomFilterString(backup.customFilterString)
        if (backup.crossfadeEnabled) {
            onRestoreCrossfade?.invoke(true)
        }

        clearBackup()
        return true
    }

    suspend fun clearBackup() {
        jsonStore.putJson(BACKUP_KEY, BitPerfectBackup())
    }
}
