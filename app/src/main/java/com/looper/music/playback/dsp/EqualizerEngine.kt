package com.looper.music.playback.dsp

import android.content.Context
import android.media.audiofx.DynamicsProcessing
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.looper.music.core.defaults.AppDefaults
import com.looper.music.core.preferences.AppJsonStore
import com.looper.music.data.db.SongDao
import com.looper.music.data.db.SongEntity
import com.looper.music.data.settings.SettingsRepository
import com.looper.music.platform.AudioRouteEvent
import com.looper.music.platform.AudioRouteMonitor
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import java.util.concurrent.CopyOnWriteArrayList
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

object EqBandSpec {
    val frequenciesHz = intArrayOf(
        65, 92, 131, 185, 262, 370, 523, 740, 1000,
        1400, 2000, 2900, 4100, 5900, 8300, 11700, 16600, 20000,
    )
    val bandwidthsHz = intArrayOf(
        20, 30, 40, 60, 80, 110, 160, 220, 300,
        420, 600, 850, 1200, 1750, 2500, 3500, 5000, 6000,
    )
    const val MIN_GAIN_DB = -20.0
    const val MAX_GAIN_DB = 20.0
    const val SLOT_COUNT = 48
}

/**
 * Exact 48-slot array indices matching `AppDefaults.createDefaultEqualizerGains()`.
 */
object EqSlot {
    const val PREAMP = 18
    const val SILENCE_TRIM_ENABLED = 19
    const val SILENCE_TRIM_THRESHOLD_DB = 20
    const val CROSSFEED_ENABLED = 21
    const val CROSSFEED_STRENGTH = 22
    const val COMPRESSOR_ENABLED = 23
    const val COMPRESSOR_THRESHOLD_DB = 24
    const val COMPRESSOR_RATIO = 25
    const val COMPRESSOR_ATTACK_MS = 26
    const val COMPRESSOR_RELEASE_MS = 27
    const val LOUDNORM_ENABLED = 28
    const val LOUDNORM_TARGET_LUFS = 29
    const val STEREO_WIDTH_ENABLED = 30
    const val STEREO_WIDTH_FACTOR = 31
    const val BASS_BOOST_DB = 32
    const val TREBLE_BOOST_DB = 33
    const val PITCH = 34
    const val TEMPO = 35
    const val REPLAYGAIN_MODE = 36
    const val REPLAYGAIN_PREAMP_DB = 37
    const val SPEECH_ENABLED = 38
    const val SPEECH_HPF_HZ = 39
    const val SPEECH_LPF_HZ = 40
    const val LOFI_ENABLED = 41
    const val REVERB_ENABLED = 42
    const val SURROUND_ENABLED = 43
    const val TONE_SHELVING_ENABLED = 44
    const val PITCH_TEMPO_ENABLED = 45

    fun clamp(slot: Int, value: Double): Double = when {
        slot in 0..17 -> value.coerceIn(-20.0, 20.0)
        slot == PREAMP -> value.coerceIn(-12.0, 12.0)
        slot == SILENCE_TRIM_THRESHOLD_DB -> value.coerceIn(-60.0, -30.0)
        slot == CROSSFEED_STRENGTH -> value.coerceIn(0.0, 1.0)
        slot == COMPRESSOR_THRESHOLD_DB -> value.coerceIn(-40.0, 0.0)
        slot == COMPRESSOR_RATIO -> value.coerceIn(1.0, 20.0)
        slot == COMPRESSOR_ATTACK_MS -> value.coerceIn(0.01, 2000.0)
        slot == COMPRESSOR_RELEASE_MS -> value.coerceIn(0.01, 9000.0)
        slot == LOUDNORM_TARGET_LUFS -> value.coerceIn(-70.0, -5.0)
        slot == STEREO_WIDTH_FACTOR -> value.coerceIn(-10.0, 10.0)
        slot == BASS_BOOST_DB || slot == TREBLE_BOOST_DB -> value.coerceIn(-10.0, 15.0)
        slot == PITCH -> value.coerceIn(0.5, 2.0)
        slot == TEMPO -> value.coerceIn(0.5, 3.0)
        slot == REPLAYGAIN_MODE -> value.coerceIn(0.0, 2.0)
        slot == REPLAYGAIN_PREAMP_DB -> value.coerceIn(-20.0, 20.0)
        slot == SPEECH_HPF_HZ -> value.coerceIn(100.0, 300.0)
        slot == SPEECH_LPF_HZ -> value.coerceIn(3000.0, 6000.0)
        else -> value
    }

    fun ensureLength(list: List<Double>): List<Double> {
        val defaults = AppDefaults.createDefaultEqualizerGains()
        val slotCount = 48
        if (list.size >= slotCount) return list.take(slotCount)
        return MutableList(slotCount) { idx ->
            if (idx < list.size) list[idx] else defaults[idx]
        }
    }
}

/**
 * Typed wrapper around Looper's 48-slot DSP / Equalizer vector (`0..47`).
 */
data class DspConfig(
    val enabled: Boolean = false,
    val gains: List<Double> = AppDefaults.createDefaultEqualizerGains(),
    val autoEqBandsDb: List<Double>? = null,
    val autoEqPreampDb: Double = 0.0,
) {
    fun bandGain(index: Int): Double = gains.getOrElse(index) { 0.0 }.coerceIn(-20.0, 20.0)
    val preampDb: Double get() = gains.getOrElse(EqSlot.PREAMP) { 0.0 }.coerceIn(-12.0, 12.0)
    val silenceTrimEnabled: Boolean get() = gains.getOrElse(EqSlot.SILENCE_TRIM_ENABLED) { 0.0 } >= 0.5
    val silenceTrimThresholdDb: Double get() = gains.getOrElse(EqSlot.SILENCE_TRIM_THRESHOLD_DB) { -50.0 }.coerceIn(-60.0, -30.0)
    val crossfeedEnabled: Boolean get() = gains.getOrElse(EqSlot.CROSSFEED_ENABLED) { 0.0 } >= 0.5
    val crossfeedStrength: Double get() = gains.getOrElse(EqSlot.CROSSFEED_STRENGTH) { 0.2 }.coerceIn(0.0, 1.0)
    val compressorEnabled: Boolean get() = gains.getOrElse(EqSlot.COMPRESSOR_ENABLED) { 0.0 } >= 0.5
    val compressorThresholdDb: Double get() = gains.getOrElse(EqSlot.COMPRESSOR_THRESHOLD_DB) { -20.0 }.coerceIn(-40.0, 0.0)
    val compressorRatio: Double get() = gains.getOrElse(EqSlot.COMPRESSOR_RATIO) { 2.0 }.coerceIn(1.0, 20.0)
    val compressorAttackMs: Double get() = gains.getOrElse(EqSlot.COMPRESSOR_ATTACK_MS) { 20.0 }.coerceIn(0.01, 2000.0)
    val compressorReleaseMs: Double get() = gains.getOrElse(EqSlot.COMPRESSOR_RELEASE_MS) { 250.0 }.coerceIn(0.01, 9000.0)
    val loudnormEnabled: Boolean get() = gains.getOrElse(EqSlot.LOUDNORM_ENABLED) { 0.0 } >= 0.5
    val loudnormTargetLufs: Double get() = gains.getOrElse(EqSlot.LOUDNORM_TARGET_LUFS) { -24.0 }.coerceIn(-70.0, -5.0)
    val stereoWidthEnabled: Boolean get() = gains.getOrElse(EqSlot.STEREO_WIDTH_ENABLED) { 0.0 } >= 0.5
    val stereoWidthFactor: Double get() = gains.getOrElse(EqSlot.STEREO_WIDTH_FACTOR) { 2.5 }.coerceIn(-10.0, 10.0)
    val bassBoostDb: Double get() = gains.getOrElse(EqSlot.BASS_BOOST_DB) { 0.0 }.coerceIn(-10.0, 15.0)
    val trebleBoostDb: Double get() = gains.getOrElse(EqSlot.TREBLE_BOOST_DB) { 0.0 }.coerceIn(-10.0, 15.0)
    val pitch: Float get() = if (pitchTempoEnabled) gains.getOrElse(EqSlot.PITCH) { 1.0 }.toFloat().coerceIn(0.5f, 2.0f) else 1.0f
    val tempo: Float get() = if (pitchTempoEnabled) gains.getOrElse(EqSlot.TEMPO) { 1.0 }.toFloat().coerceIn(0.5f, 3.0f) else 1.0f
    val replayGainMode: Int get() = gains.getOrElse(EqSlot.REPLAYGAIN_MODE) { 0.0 }.toInt().coerceIn(0, 2)
    val replayGainPreampDb: Double get() = gains.getOrElse(EqSlot.REPLAYGAIN_PREAMP_DB) { 0.0 }.coerceIn(-20.0, 20.0)
    val speechFilterEnabled: Boolean get() = gains.getOrElse(EqSlot.SPEECH_ENABLED) { 0.0 } >= 0.5
    val speechHighpassHz: Double get() = gains.getOrElse(EqSlot.SPEECH_HPF_HZ) { 150.0 }.coerceIn(100.0, 300.0)
    val speechLowpassHz: Double get() = gains.getOrElse(EqSlot.SPEECH_LPF_HZ) { 4000.0 }.coerceIn(3000.0, 6000.0)
    val lofiEnabled: Boolean get() = gains.getOrElse(EqSlot.LOFI_ENABLED) { 0.0 } >= 0.5
    val reverbEnabled: Boolean get() = gains.getOrElse(EqSlot.REVERB_ENABLED) { 0.0 } >= 0.5
    val surroundEnabled: Boolean get() = gains.getOrElse(EqSlot.SURROUND_ENABLED) { 0.0 } >= 0.5
    val toneShelvingEnabled: Boolean get() = gains.getOrElse(EqSlot.TONE_SHELVING_ENABLED) { 1.0 } >= 0.5
    val pitchTempoEnabled: Boolean get() = gains.getOrElse(EqSlot.PITCH_TEMPO_ENABLED) { 1.0 } >= 0.5
}

@Serializable
data class AudioLabSettings(
    val monoEnabled: Boolean = false,
    val autoEqEnabled: Boolean = false,
    val autoEqBass: Double = 0.0,
    val autoEqTilt: Double = 0.0,
    val autoEqSelectedProfile: String? = null,
    val autoEqProfileText: String? = null,
    val customFilterString: String = "",
)

@Serializable
data class CustomEqPreset(
    val name: String,
    val gains: List<Double>,
)

data class EqualizerStateSnapshot(
    val dspConfig: DspConfig = DspConfig(),
    val globalGains: List<Double> = AppDefaults.createDefaultEqualizerGains(),
    val currentSongHasCustom: Boolean = false,
    val audioLab: AudioLabSettings = AudioLabSettings(),
    val isSpeakerOutput: Boolean = false,
    val activeDeviceKey: String = "speaker",
    val customPresets: List<CustomEqPreset> = emptyList(),
)

typealias EqualizerState = EqualizerStateSnapshot

/**
 * Pure-Kotlin per-song vs global EQ scope & persistence policy, shared by [EqualizerEngine]
 * and unit tests.
 */
interface SongEqStore {
    suspend fun updateSongEqualizer(songId: Long, hasCustom: Boolean, gains: List<Double>?)
    suspend fun getAllSongs(): List<SongEntity>
    suspend fun updateGlobalEqualizerGains(gains: List<Double>)
}

object EqScopePolicy {
    data class ResolvedSongProfile(
        val gains: List<Double>,
        val hasCustom: Boolean,
    )

    fun resolveForSong(
        song: SongEntity?,
        globalGains: List<Double>,
        globalMode: Boolean,
    ): ResolvedSongProfile {
        val normalizedGlobal = EqSlot.ensureLength(globalGains)
        val hasOwnProfile = song != null && song.hasCustomEqualizer && !song.equalizerGains.isNullOrEmpty()
        val useGlobal = globalMode && !hasOwnProfile
        val gains = when {
            useGlobal -> normalizedGlobal
            hasOwnProfile -> EqSlot.ensureLength(song!!.equalizerGains!!)
            else -> AppDefaults.createDefaultEqualizerGains()
        }
        return ResolvedSongProfile(gains = gains, hasCustom = hasOwnProfile)
    }

    fun editsGlobal(globalMode: Boolean, currentSongHasCustom: Boolean): Boolean =
        globalMode && !currentSongHasCustom
}

/**
 * Stateful pure-Kotlin coordinator for per-song vs global EQ edits and deferred persistence
 * (500ms debounce in [EqualizerEngine], immediate flush on song change).
 */
class PerSongEqSession(
    private val store: SongEqStore,
    initialGlobalGains: List<Double> = AppDefaults.createDefaultEqualizerGains(),
    initialGlobalMode: Boolean = true,
) {
    var globalMode: Boolean = initialGlobalMode
    var globalGains: List<Double> = EqSlot.ensureLength(initialGlobalGains)
        private set
    var activeGains: List<Double> = globalGains
        private set
    var currentSong: SongEntity? = null
        private set
    var currentSongHasCustom: Boolean = false
        private set

    private var pendingGlobalGains: List<Double>? = null
    private var pendingSongGains: List<Double>? = null
    private var pendingSaveSong: SongEntity? = null

    suspend fun onSongChanged(song: SongEntity?) {
        flushPendingSave()
        currentSong = song
        val resolved = EqScopePolicy.resolveForSong(song, globalGains, globalMode)
        activeGains = resolved.gains
        currentSongHasCustom = resolved.hasCustom
    }

    fun editSlots(slotValues: Map<Int, Double>): List<Double> {
        val editsGlobal = EqScopePolicy.editsGlobal(globalMode, currentSongHasCustom)
        val updated = EqSlot.ensureLength(activeGains).toMutableList()
        for ((slot, rawVal) in slotValues) {
            if (slot in 0 until EqBandSpec.SLOT_COUNT) {
                updated[slot] = EqSlot.clamp(slot, rawVal)
            }
        }
        if (slotValues[EqSlot.LOUDNORM_ENABLED]?.let { it >= 0.5 } == true) {
            updated[EqSlot.REPLAYGAIN_MODE] = 0.0
        } else if (slotValues[EqSlot.REPLAYGAIN_MODE]?.let { it >= 0.5 } == true) {
            updated[EqSlot.LOUDNORM_ENABLED] = 0.0
        }
        activeGains = updated
        if (editsGlobal) {
            globalGains = updated
            currentSongHasCustom = false
            pendingGlobalGains = updated
        } else {
            currentSongHasCustom = true
            pendingSongGains = updated
            pendingSaveSong = currentSong
        }
        return updated
    }

    fun applyBuiltInPreset(presetName: String): List<Double> {
        val next = BuiltInEqPresets.applyPresetToGains(presetName, activeGains)
        return editSlots(next.mapIndexed { idx, v -> idx to v }.toMap())
    }

    suspend fun flushPendingSave() {
        val gGains = pendingGlobalGains
        val sGains = pendingSongGains
        val song = pendingSaveSong
        pendingGlobalGains = null
        pendingSongGains = null
        pendingSaveSong = null

        if (gGains != null) {
            store.updateGlobalEqualizerGains(gGains)
        }
        if (sGains != null && song != null) {
            store.updateSongEqualizer(song.id, true, sGains)
            if (currentSong?.id == song.id) {
                currentSong = currentSong?.copy(hasCustomEqualizer = true, equalizerGains = sGains)
            }
        }
    }

    suspend fun resetCurrentSongToDefault() {
        flushPendingSave()
        val song = currentSong
        if (song != null) {
            store.updateSongEqualizer(song.id, false, null)
            currentSong = song.copy(hasCustomEqualizer = false, equalizerGains = null)
        }
        activeGains = if (globalMode) globalGains else AppDefaults.createDefaultEqualizerGains()
        currentSongHasCustom = false
    }

    suspend fun applyCurrentGainsToGlobal() {
        flushPendingSave()
        val active = EqSlot.ensureLength(activeGains)
        globalGains = active
        store.updateGlobalEqualizerGains(active)
    }

    suspend fun resetAllSongsEqualizerData() {
        flushPendingSave()
        for (song in store.getAllSongs()) {
            if (song.hasCustomEqualizer || song.equalizerGains != null) {
                store.updateSongEqualizer(song.id, false, null)
            }
        }
        currentSong = currentSong?.copy(hasCustomEqualizer = false, equalizerGains = null)
        activeGains = globalGains
        currentSongHasCustom = false
    }
}

object BuiltInEqPresets {
    val all: LinkedHashMap<String, List<Double>> = linkedMapOf(
        "Flat" to List(18) { 0.0 },
        "Bass Booster" to listOf(2.5, 2.5, 2.0, 2.0, 1.5, 1.0, 0.5, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0),
        "Treble Booster" to listOf(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.5, 1.0, 1.5, 2.0, 2.0, 2.5, 2.5, 2.5, 2.5),
        "Vocal Booster" to listOf(-1.0, -1.0, -0.5, 0.0, 0.5, 1.0, 1.5, 2.0, 2.0, 2.0, 1.5, 1.0, 0.5, 0.0, -0.5, -1.0, -1.0, -1.0),
        "Electronic" to listOf(2.0, 1.5, 1.0, 0.5, 0.0, -0.5, 0.5, 1.0, 1.0, 0.5, 1.0, 1.5, 2.0, 2.0, 1.5, 1.0, 2.0, 1.5),
        "Rock" to listOf(1.5, 1.5, 1.0, 0.5, -0.5, -1.0, -1.0, -0.5, 0.0, 0.5, 1.0, 1.0, 1.5, 1.5, 1.5, 1.5, 1.5, 1.5),
        "Pop" to listOf(-0.5, -0.5, -0.5, 0.0, 0.5, 1.0, 1.5, 1.5, 1.5, 1.0, 0.5, 0.0, -0.5, -0.5, -0.5, -0.5, -0.5, -0.5),
        "Jazz" to listOf(1.5, 1.5, 1.0, 0.5, 0.5, 1.0, 1.0, 0.5, -0.5, -0.5, 0.0, 0.5, 0.5, 1.0, 1.0, 1.5, 1.5, 1.5),
    )

    fun applyPresetToGains(presetName: String, currentGains: List<Double>): List<Double> {
        val bands = all[presetName] ?: return currentGains
        val next = EqSlot.ensureLength(currentGains).toMutableList()
        for (i in 0 until 18) {
            next[i] = bands[i].coerceIn(-20.0, 20.0)
        }
        when (presetName) {
            "Flat" -> {
                next[EqSlot.BASS_BOOST_DB] = 0.0
                next[EqSlot.TREBLE_BOOST_DB] = 0.0
                next[EqSlot.TONE_SHELVING_ENABLED] = 0.0
            }
            "Bass Booster" -> {
                next[EqSlot.BASS_BOOST_DB] = 4.0
                next[EqSlot.TREBLE_BOOST_DB] = 0.0
                next[EqSlot.TONE_SHELVING_ENABLED] = 1.0
            }
            "Treble Booster" -> {
                next[EqSlot.BASS_BOOST_DB] = 0.0
                next[EqSlot.TREBLE_BOOST_DB] = 4.0
                next[EqSlot.TONE_SHELVING_ENABLED] = 1.0
            }
            "Vocal Booster" -> {
                next[EqSlot.BASS_BOOST_DB] = -1.0
                next[EqSlot.TREBLE_BOOST_DB] = 0.5
                next[EqSlot.TONE_SHELVING_ENABLED] = 1.0
            }
            "Electronic" -> {
                next[EqSlot.BASS_BOOST_DB] = 2.0
                next[EqSlot.TREBLE_BOOST_DB] = 1.5
                next[EqSlot.TONE_SHELVING_ENABLED] = 1.0
            }
            "Rock" -> {
                next[EqSlot.BASS_BOOST_DB] = 2.0
                next[EqSlot.TREBLE_BOOST_DB] = 1.0
                next[EqSlot.TONE_SHELVING_ENABLED] = 1.0
            }
            "Pop" -> {
                next[EqSlot.BASS_BOOST_DB] = -0.5
                next[EqSlot.TREBLE_BOOST_DB] = 1.0
                next[EqSlot.TONE_SHELVING_ENABLED] = 1.0
            }
            "Jazz" -> {
                next[EqSlot.BASS_BOOST_DB] = 1.5
                next[EqSlot.TREBLE_BOOST_DB] = 0.5
                next[EqSlot.TONE_SHELVING_ENABLED] = 1.0
            }
        }
        return next
    }
}

/**
 * Full 48-slot Equalizer & DSP engine combining:
 * - Android [DynamicsProcessing] (18-band PreEQ + AutoEQ sum, InputGain, 1-band MBC, 18-band PostEQ bass/treble shelves, `-0.5 dBFS` Limiter)
 * - [LooperAudioProcessor] (Silence Trim, Bauer Crossfeed, Loudnorm AGC, Mid/Side Width, Speech HPF/LPF, Lo-Fi, Reverb, Virtual Surround, Mono, PCM FFT Tap)
 * - ExoPlayer [PlaybackParameters] (Pitch & Tempo — always active even when master EQ is off)
 * - 500ms-debounced DataStore persistence, per-song Room overrides, `custom_eq_presets`, `audio_lab_settings_v1`, and 800ms-debounced per-device AutoEQ auto-switch.
 */
@OptIn(UnstableApi::class)
@Singleton
class EqualizerEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val songDao: SongDao,
    private val jsonStore: AppJsonStore,
    private val autoEqRepository: AutoEqRepository,
    private val audioRouteMonitor: AudioRouteMonitor,
    val audioProcessor: LooperAudioProcessor,
) {
    companion object {
        private const val TAG = "EqualizerEngine"
        private const val AUDIO_LAB_KEY = "audio_lab_settings_v1"
        private const val CUSTOM_PRESETS_KEY = "custom_eq_presets"
        private const val SAVE_DEBOUNCE_MS = 500L
        private const val ROUTE_SETTLE_MS = 800L
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var dynamics: DynamicsProcessing? = null
    private var attachedSessionId: Int = 0
    private val attachedPlayers = CopyOnWriteArrayList<ExoPlayer>()

    private var lastConfig = DspConfig()
    private var currentSong: SongEntity? = null
    private var autoAppliedDeviceKey: String? = null

    private var saveDebounceJob: Job? = null
    private var routeSettleJob: Job? = null
    private var pendingGlobalGains: List<Double>? = null
    private var pendingSongGains: List<Double>? = null
    private var pendingSaveSong: SongEntity? = null

    private val _state = MutableStateFlow(EqualizerStateSnapshot())
    val state: StateFlow<EqualizerStateSnapshot> = _state.asStateFlow()

    init {
        scope.launch { loadInitialState() }
        observeRouteChanges()
    }

    private suspend fun loadInitialState() {
        val settings = settingsRepository.settings.first()
        val global = EqSlot.ensureLength(settings.globalEqualizerGains)
        val audioLab = jsonStore.getJson<AudioLabSettings>(AUDIO_LAB_KEY) ?: AudioLabSettings()
        val presets = jsonStore.getJson<List<CustomEqPreset>>(CUSTOM_PRESETS_KEY) ?: emptyList()
        val isSpeaker = autoEqRepository.isSpeakerOutput()
        val deviceKey = autoEqRepository.currentDeviceKey()

        val initialConfig = buildEffectiveConfig(
            enabled = settings.equalizerEnabled,
            gains = global,
            audioLab = audioLab,
            isSpeaker = isSpeaker,
        )
        _state.value = EqualizerStateSnapshot(
            dspConfig = initialConfig,
            globalGains = global,
            currentSongHasCustom = false,
            audioLab = audioLab,
            isSpeakerOutput = isSpeaker,
            activeDeviceKey = deviceKey,
            customPresets = presets,
        )
        apply(initialConfig)
        applyDeviceProfile()
    }

    private fun observeRouteChanges() {
        scope.launch {
            audioRouteMonitor.events.collect { event ->
                if (event == AudioRouteEvent.OutputDevicesChanged) {
                    routeSettleJob?.cancel()
                    routeSettleJob = scope.launch {
                        delay(ROUTE_SETTLE_MS)
                        applyDeviceProfile()
                    }
                }
            }
        }
    }

    /**
     * Attaches an [ExoPlayer] instance so pitch/tempo (`PlaybackParameters`) stay synchronized
     * even when master EQ is turned off.
     */
    fun attachPlayer(player: ExoPlayer) {
        if (!attachedPlayers.contains(player)) {
            attachedPlayers.add(player)
        }
        player.playbackParameters = currentPlaybackParameters()
    }

    fun detachPlayer(player: ExoPlayer) {
        attachedPlayers.remove(player)
    }

    fun currentPlaybackParameters(): PlaybackParameters =
        PlaybackParameters(lastConfig.tempo, lastConfig.pitch)

    fun attachToSession(audioSessionId: Int) {
        if (audioSessionId <= 0 || audioSessionId == attachedSessionId) return
        releaseDynamicsOnly()
        runCatching {
            val config = DynamicsProcessing.Config.Builder(
                DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                2,
                true, 18,
                true, 1,
                true, 18,
                true,
            ).build()
            dynamics = DynamicsProcessing(0, audioSessionId, config).apply {
                enabled = lastConfig.enabled
            }
            attachedSessionId = audioSessionId
            apply(lastConfig)
        }.onFailure {
            Log.w(TAG, "DynamicsProcessing attach failed for session $audioSessionId", it)
        }
    }

    fun apply(cfg: DspConfig) {
        lastConfig = cfg
        val audioLab = _state.value.audioLab

        // Update PCM-stage processor (always updated so mono + PCM tap work even when EQ is off)
        audioProcessor.updateParams(
            ProcessorDspParams.fromDspConfig(cfg, monoEnabled = audioLab.monoEnabled),
        )

        // Update ExoPlayer PlaybackParameters (always active even when master EQ is off!)
        val params = PlaybackParameters(cfg.tempo, cfg.pitch)
        for (player in attachedPlayers) {
            runCatching {
                if (player.playbackParameters != params) {
                    player.playbackParameters = params
                }
            }
        }

        val dp = dynamics ?: return
        runCatching {
            dp.enabled = cfg.enabled
            val totalPreamp = (cfg.preampDb + cfg.autoEqPreampDb).toFloat().coerceIn(-18f, 12f)
            dp.setInputGainAllChannelsTo(totalPreamp)

            // 1. PreEQ: 18 user peaking bands + AutoEQ sum
            val preEq = DynamicsProcessing.Eq(true, true, 18)
            for (i in 0 until 18) {
                val freq = EqBandSpec.frequenciesHz[i].toFloat()
                val autoEqOffset = cfg.autoEqBandsDb?.getOrElse(i) { 0.0 } ?: 0.0
                val gain = (cfg.bandGain(i) + autoEqOffset).toFloat().coerceIn(-20f, 20f)
                preEq.setBand(i, DynamicsProcessing.EqBand(true, freq, gain))
            }
            dp.setPreEqAllChannelsTo(preEq)

            // 2. MBC: 1-band Dynamic Range Compressor (slots 23..27)
            val mbc = DynamicsProcessing.Mbc(cfg.compressorEnabled, cfg.compressorEnabled, 1)
            val mbcBand = DynamicsProcessing.MbcBand(
                cfg.compressorEnabled,
                20_000f,
                cfg.compressorAttackMs.toFloat(),
                cfg.compressorReleaseMs.toFloat(),
                cfg.compressorRatio.toFloat(),
                cfg.compressorThresholdDb.toFloat(),
                4f,
                -45f,
                1f,
                0f,
                0f,
            )
            mbc.setBand(0, mbcBand)
            dp.setMbcAllChannelsTo(mbc)

            // 3. PostEQ: Bass (100 Hz low-shelf) & Treble (8000 Hz high-shelf) tone shelving (slots 32, 33, 44)
            val postEqEnabled = cfg.toneShelvingEnabled &&
                (cfg.bassBoostDb != 0.0 || cfg.trebleBoostDb != 0.0)
            val postEq = DynamicsProcessing.Eq(postEqEnabled, postEqEnabled, 18)
            for (i in 0 until 18) {
                val freq = EqBandSpec.frequenciesHz[i].toDouble()
                val shelfDb = if (postEqEnabled) {
                    var s = 0.0
                    if (cfg.bassBoostDb != 0.0) {
                        s += shelfMagnitudeDb("LSC", 100.0, cfg.bassBoostDb, 0.707, freq)
                    }
                    if (cfg.trebleBoostDb != 0.0) {
                        s += shelfMagnitudeDb("HSC", 8000.0, cfg.trebleBoostDb, 0.707, freq)
                    }
                    s.toFloat().coerceIn(-15f, 15f)
                } else {
                    0f
                }
                postEq.setBand(i, DynamicsProcessing.EqBand(postEqEnabled, freq.toFloat(), shelfDb))
            }
            dp.setPostEqAllChannelsTo(postEq)

            // 4. Limiter at -0.5 dBFS (0.944f linear ceiling)
            val limiter = DynamicsProcessing.Limiter(
                true, true, 0,
                5f, 80f, 10f, -0.5f, 0f,
            )
            dp.setLimiterAllChannelsTo(limiter)
        }.onFailure {
            Log.w(TAG, "Failed applying DSP config", it)
        }
    }

    fun release() {
        flushPendingSave()
        routeSettleJob?.cancel()
        releaseDynamicsOnly()
        attachedPlayers.clear()
    }

    private fun releaseDynamicsOnly() {
        runCatching { dynamics?.release() }
        dynamics = null
        attachedSessionId = 0
    }

    // =========================================================================
    // Song Lifecycle & Persistence (500ms debounce + flush on song change)
    // =========================================================================

    fun onSongChanged(song: SongEntity?) {
        flushPendingSave()
        currentSong = song

        scope.launch {
            val settings = settingsRepository.settings.first()
            val global = EqSlot.ensureLength(settings.globalEqualizerGains)
            val resolved = EqScopePolicy.resolveForSong(song, global, settings.equalizerGlobalMode)

            val cur = _state.value
            val cfg = buildEffectiveConfig(
                enabled = settings.equalizerEnabled,
                gains = resolved.gains,
                audioLab = cur.audioLab,
                isSpeaker = cur.isSpeakerOutput,
            )
            _state.value = cur.copy(
                dspConfig = cfg,
                globalGains = global,
                currentSongHasCustom = resolved.hasCustom,
            )
            apply(cfg)
        }
    }

    suspend fun toggleEqualizer(enabled: Boolean) {
        settingsRepository.updateEqualizerEnabled(enabled)
        val cur = _state.value
        val cfg = cur.dspConfig.copy(enabled = enabled)
        _state.value = cur.copy(dspConfig = cfg)
        apply(cfg)
    }

    suspend fun setBandGain(slot: Int, value: Double) {
        setMultipleBands(mapOf(slot to value))
    }

    suspend fun setMultipleBands(slotValues: Map<Int, Double>) {
        val settings = settingsRepository.settings.first()
        val cur = _state.value
        val editsGlobal = settings.equalizerGlobalMode && !cur.currentSongHasCustom

        val updated = EqSlot.ensureLength(cur.dspConfig.gains).toMutableList()
        for ((slot, rawVal) in slotValues) {
            if (slot in 0 until EqBandSpec.SLOT_COUNT) {
                updated[slot] = EqSlot.clamp(slot, rawVal)
            }
        }
        // Mutual exclusion: Loudnorm (28) vs ReplayGain (36)
        if (slotValues[EqSlot.LOUDNORM_ENABLED]?.let { it >= 0.5 } == true) {
            updated[EqSlot.REPLAYGAIN_MODE] = 0.0
        } else if (slotValues[EqSlot.REPLAYGAIN_MODE]?.let { it >= 0.5 } == true) {
            updated[EqSlot.LOUDNORM_ENABLED] = 0.0
        }

        val cfg = buildEffectiveConfig(
            enabled = cur.dspConfig.enabled,
            gains = updated,
            audioLab = cur.audioLab,
            isSpeaker = cur.isSpeakerOutput,
        )

        _state.value = cur.copy(
            dspConfig = cfg,
            globalGains = if (editsGlobal) updated else cur.globalGains,
            currentSongHasCustom = !editsGlobal,
        )
        apply(cfg)

        if (editsGlobal) {
            scheduleDebouncedSave(globalGains = updated, songGains = null)
        } else {
            scheduleDebouncedSave(globalGains = null, songGains = updated)
        }
    }

    suspend fun applyBuiltInPreset(presetName: String) {
        val cur = _state.value
        val nextGains = BuiltInEqPresets.applyPresetToGains(presetName, cur.dspConfig.gains)
        val map = nextGains.mapIndexed { idx, v -> idx to v }.toMap()
        setMultipleBands(map)
    }

    suspend fun applyCustomPreset(gains: List<Double>) {
        val normalized = EqSlot.ensureLength(gains)
        val map = normalized.mapIndexed { idx, v -> idx to v }.toMap()
        setMultipleBands(map)
    }

    suspend fun resetBandsFlat() {
        val map = (0 until 18).associateWith { 0.0 }
        setMultipleBands(map)
    }

    suspend fun resetAllFlat() {
        val defaults = AppDefaults.createDefaultEqualizerGains()
        setMultipleBands(defaults.mapIndexed { idx, v -> idx to v }.toMap())
    }

    suspend fun resetCurrentSongToDefault() {
        flushPendingSave()
        val song = currentSong
        if (song != null) {
            songDao.updateEqualizer(song.id, false, null)
            currentSong = song.copy(hasCustomEqualizer = false, equalizerGains = null)
        }
        val settings = settingsRepository.settings.first()
        val global = EqSlot.ensureLength(settings.globalEqualizerGains)
        val nextGains = if (settings.equalizerGlobalMode) global else AppDefaults.createDefaultEqualizerGains()
        val cur = _state.value
        val cfg = buildEffectiveConfig(cur.dspConfig.enabled, nextGains, cur.audioLab, cur.isSpeakerOutput)
        _state.value = cur.copy(dspConfig = cfg, globalGains = global, currentSongHasCustom = false)
        apply(cfg)
    }

    suspend fun applyCurrentGainsToGlobal() {
        flushPendingSave()
        val active = EqSlot.ensureLength(_state.value.dspConfig.gains)
        settingsRepository.updateGlobalEqualizerGains(active)
        _state.value = _state.value.copy(globalGains = active)
    }

    suspend fun resetAllSongsEqualizerData() {
        flushPendingSave()
        val allSongs = songDao.getAllSongs()
        for (song in allSongs) {
            if (song.hasCustomEqualizer || song.equalizerGains != null) {
                songDao.updateEqualizer(song.id, false, null)
            }
        }
        val settings = settingsRepository.settings.first()
        val global = EqSlot.ensureLength(settings.globalEqualizerGains)
        val cur = _state.value
        val cfg = buildEffectiveConfig(cur.dspConfig.enabled, global, cur.audioLab, cur.isSpeakerOutput)
        _state.value = cur.copy(dspConfig = cfg, globalGains = global, currentSongHasCustom = false)
        apply(cfg)
    }

    // =========================================================================
    // Audio Lab & AutoEQ Controls
    // =========================================================================

    suspend fun setMonoEnabled(enabled: Boolean) {
        updateAudioLab { it.copy(monoEnabled = enabled) }
    }

    suspend fun setCustomFilterString(filter: String) {
        updateAudioLab { it.copy(customFilterString = filter) }
    }

    suspend fun setAutoEqEnabled(enabled: Boolean) {
        updateAudioLab { it.copy(autoEqEnabled = enabled) }
    }

    suspend fun setAutoEqBass(bassDb: Double) {
        updateAudioLab { it.copy(autoEqBass = bassDb.coerceIn(-12.0, 12.0)) }
    }

    suspend fun setAutoEqTilt(tiltDbPerOct: Double) {
        updateAudioLab { it.copy(autoEqTilt = tiltDbPerOct.coerceIn(-1.5, 1.5)) }
    }

    suspend fun setAutoEqProfile(profile: AutoEqProfile?) {
        updateAudioLab {
            it.copy(
                autoEqSelectedProfile = profile?.name,
                autoEqProfileText = profile?.rawText,
                autoEqEnabled = profile != null,
            )
        }
    }

    /**
     * Checks the current audio output device and applies any saved AutoEQ profile
     * (after 800ms settle from [AudioRouteMonitor]), automatically bypassing on speaker.
     */
    suspend fun applyDeviceProfile() {
        val isSpeaker = autoEqRepository.isSpeakerOutput()
        val deviceKey = autoEqRepository.currentDeviceKey()
        val saved = autoEqRepository.getSavedDevices()
        val savedProfileName = saved[deviceKey]

        if (isSpeaker || savedProfileName == null) {
            if (autoAppliedDeviceKey != null) {
                autoAppliedDeviceKey = null
                updateAudioLab(isSpeakerOverride = isSpeaker, deviceKeyOverride = deviceKey) {
                    it.copy(autoEqEnabled = false)
                }
            } else {
                refreshAudioLabState(isSpeaker = isSpeaker, deviceKey = deviceKey)
            }
            return
        }

        val currentLab = _state.value.audioLab
        var profileText = currentLab.autoEqProfileText
        var profileName = currentLab.autoEqSelectedProfile
        if (profileName != savedProfileName || profileText.isNullOrBlank()) {
            val resolved = autoEqRepository.resolveSavedProfileForDevice(deviceKey)
            if (resolved != null) {
                profileName = resolved.name
                profileText = resolved.rawText
            }
        }
        autoAppliedDeviceKey = deviceKey
        updateAudioLab(isSpeakerOverride = isSpeaker, deviceKeyOverride = deviceKey) {
            it.copy(
                autoEqEnabled = true,
                autoEqSelectedProfile = profileName ?: savedProfileName,
                autoEqProfileText = profileText,
            )
        }
    }

    private suspend fun updateAudioLab(
        isSpeakerOverride: Boolean? = null,
        deviceKeyOverride: String? = null,
        transform: (AudioLabSettings) -> AudioLabSettings,
    ) {
        val cur = _state.value
        val nextLab = transform(cur.audioLab)
        jsonStore.putJson(AUDIO_LAB_KEY, nextLab)
        val isSpeaker = isSpeakerOverride ?: autoEqRepository.isSpeakerOutput()
        val deviceKey = deviceKeyOverride ?: autoEqRepository.currentDeviceKey()
        val cfg = buildEffectiveConfig(cur.dspConfig.enabled, cur.dspConfig.gains, nextLab, isSpeaker)
        _state.value = cur.copy(
            dspConfig = cfg,
            audioLab = nextLab,
            isSpeakerOutput = isSpeaker,
            activeDeviceKey = deviceKey,
        )
        apply(cfg)
    }

    private fun refreshAudioLabState(isSpeaker: Boolean, deviceKey: String) {
        val cur = _state.value
        val cfg = buildEffectiveConfig(cur.dspConfig.enabled, cur.dspConfig.gains, cur.audioLab, isSpeaker)
        _state.value = cur.copy(
            dspConfig = cfg,
            isSpeakerOutput = isSpeaker,
            activeDeviceKey = deviceKey,
        )
        apply(cfg)
    }

    // =========================================================================
    // Custom EQ Presets (`custom_eq_presets`)
    // =========================================================================

    suspend fun saveCustomPreset(name: String, gains: List<Double> = _state.value.dspConfig.gains) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        val preset = CustomEqPreset(trimmed, EqSlot.ensureLength(gains))
        val updated = _state.value.customPresets.filterNot { it.name == trimmed } + preset
        jsonStore.putJson(CUSTOM_PRESETS_KEY, updated)
        _state.value = _state.value.copy(customPresets = updated)
    }

    suspend fun deleteCustomPreset(name: String) {
        val updated = _state.value.customPresets.filterNot { it.name == name }
        jsonStore.putJson(CUSTOM_PRESETS_KEY, updated)
        _state.value = _state.value.copy(customPresets = updated)
    }

    suspend fun mergeCustomPresets(imported: List<CustomEqPreset>) {
        val existingNames = _state.value.customPresets.map { it.name }.toSet()
        val toAdd = imported.filterNot { it.name in existingNames }
        if (toAdd.isEmpty()) return
        val updated = _state.value.customPresets + toAdd
        jsonStore.putJson(CUSTOM_PRESETS_KEY, updated)
        _state.value = _state.value.copy(customPresets = updated)
    }

    // =========================================================================
    // Helpers
    // =========================================================================

    private fun scheduleDebouncedSave(globalGains: List<Double>?, songGains: List<Double>?) {
        saveDebounceJob?.cancel()
        if (globalGains != null) pendingGlobalGains = globalGains
        if (songGains != null) {
            pendingSongGains = songGains
            pendingSaveSong = currentSong
        }
        saveDebounceJob = scope.launch {
            delay(SAVE_DEBOUNCE_MS)
            flushPendingSave()
        }
    }

    fun flushPendingSave() {
        saveDebounceJob?.cancel()
        saveDebounceJob = null
        val gGains = pendingGlobalGains
        val sGains = pendingSongGains
        val song = pendingSaveSong
        pendingGlobalGains = null
        pendingSongGains = null
        pendingSaveSong = null

        if (gGains != null) {
            scope.launch(Dispatchers.IO) {
                settingsRepository.updateGlobalEqualizerGains(gGains)
            }
        }
        if (sGains != null && song != null) {
            if (currentSong?.id == song.id) {
                currentSong = currentSong?.copy(hasCustomEqualizer = true, equalizerGains = sGains)
            }
            scope.launch(Dispatchers.IO) {
                songDao.updateEqualizer(song.id, true, sGains)
            }
        }
    }

    private fun buildEffectiveConfig(
        enabled: Boolean,
        gains: List<Double>,
        audioLab: AudioLabSettings,
        isSpeaker: Boolean,
    ): DspConfig {
        val autoEqActive = audioLab.autoEqEnabled &&
            !isSpeaker &&
            !audioLab.autoEqProfileText.isNullOrBlank()

        var autoEqPreamp = 0.0
        var autoEqBands: List<Double>? = null
        if (autoEqActive) {
            val parsed = autoEqRepository.parseParametricEq(
                name = audioLab.autoEqSelectedProfile ?: "AutoEQ",
                raw = audioLab.autoEqProfileText!!,
            )
            val evaluated = autoEqRepository.evaluateAt18Bands(
                profile = parsed,
                bassDb = audioLab.autoEqBass,
                tiltDbPerOct = audioLab.autoEqTilt,
                isSpeaker = isSpeaker,
            )
            autoEqPreamp = evaluated.first
            autoEqBands = evaluated.second
        }

        return DspConfig(
            enabled = enabled,
            gains = EqSlot.ensureLength(gains),
            autoEqBandsDb = autoEqBands,
            autoEqPreampDb = autoEqPreamp,
        )
    }

    private fun shelfMagnitudeDb(
        type: String,
        fcHz: Double,
        gainDb: Double,
        q: Double,
        evalHz: Double,
    ): Double {
        if (gainDb == 0.0) return 0.0
        val fs = 48_000.0
        val w0 = 2.0 * PI * fcHz / fs
        val alpha = sin(w0) / (2.0 * q)
        val a = 10.0.pow(gainDb / 40.0)
        val cosW0 = cos(w0)
        val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha

        val b0: Double
        val b1: Double
        val b2: Double
        val a0: Double
        val a1: Double
        val a2: Double
        if (type == "LSC") {
            b0 = a * ((a + 1) - (a - 1) * cosW0 + twoSqrtAAlpha)
            b1 = 2.0 * a * ((a - 1) - (a + 1) * cosW0)
            b2 = a * ((a + 1) - (a - 1) * cosW0 - twoSqrtAAlpha)
            a0 = (a + 1) + (a - 1) * cosW0 + twoSqrtAAlpha
            a1 = -2.0 * ((a - 1) + (a + 1) * cosW0)
            a2 = (a + 1) + (a - 1) * cosW0 - twoSqrtAAlpha
        } else {
            b0 = a * ((a + 1) + (a - 1) * cosW0 + twoSqrtAAlpha)
            b1 = -2.0 * a * ((a - 1) + (a + 1) * cosW0)
            b2 = a * ((a + 1) + (a - 1) * cosW0 - twoSqrtAAlpha)
            a0 = (a + 1) - (a - 1) * cosW0 + twoSqrtAAlpha
            a1 = 2.0 * ((a - 1) - (a + 1) * cosW0)
            a2 = (a + 1) - (a - 1) * cosW0 - twoSqrtAAlpha
        }

        val w = 2.0 * PI * evalHz / fs
        val cw1 = cos(w)
        val sw1 = sin(w)
        val cw2 = cos(2.0 * w)
        val sw2 = sin(2.0 * w)

        val numRe = b0 + b1 * cw1 + b2 * cw2
        val numIm = -(b1 * sw1 + b2 * sw2)
        val denRe = a0 + a1 * cw1 + a2 * cw2
        val denIm = -(a1 * sw1 + a2 * sw2)
        val mag2 = (numRe * numRe + numIm * numIm) / (denRe * denRe + denIm * denIm).coerceAtLeast(1e-18)
        return 10.0 * log10(mag2.coerceAtLeast(1e-18))
    }
}
