package com.looper.music.playback.crossmix

import com.looper.music.core.defaults.AppDefaults
import com.looper.music.core.preferences.AppJsonStore
import com.looper.music.data.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToLong

@Serializable
data class CrossmixSettings(
    val crossfadeEnabled: Boolean = AppDefaults.CROSSFADE_ENABLED,
    val durationSeconds: Float = AppDefaults.CROSSMIX_DURATION_SECONDS,
    val smartTransitions: Boolean = AppDefaults.CROSSMIX_SMART_TRANSITIONS,
    val beatMixing: Boolean = AppDefaults.CROSSMIX_BEAT_MIXING,
) {
    val clampedDurationSeconds: Float
        get() = durationSeconds.coerceIn(
            AppDefaults.CROSSMIX_MIN_DURATION_SECONDS,
            AppDefaults.CROSSMIX_MAX_DURATION_SECONDS,
        )

    val durationMs: Long
        get() = (clampedDurationSeconds * 1000f).roundToLong()
}

/**
 * Persists Crossmix preferences in `AppJsonStore("crossmix_settings_v1")` and keeps them
 * synchronized with `SettingsRepository` DataStore.
 */
@Singleton
class CrossmixSettingsRepository @Inject constructor(
    private val jsonStore: AppJsonStore,
    private val settingsRepository: SettingsRepository,
) {
    companion object {
        const val STORE_KEY = "crossmix_settings_v1"
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _settings = MutableStateFlow(CrossmixSettings())
    val settings: StateFlow<CrossmixSettings> = _settings.asStateFlow()

    val current: CrossmixSettings
        get() = _settings.value

    init {
        scope.launch { load() }
    }

    suspend fun load(): CrossmixSettings {
        val fromStore = jsonStore.getJson<CrossmixSettings>(STORE_KEY)
        if (fromStore != null) {
            val normalized = normalize(fromStore)
            _settings.value = normalized
            syncToDataStore(normalized)
            return normalized
        }

        val appSettings = settingsRepository.settings.first()
        val fromDataStore = normalize(
            CrossmixSettings(
                crossfadeEnabled = appSettings.crossfadeEnabled,
                durationSeconds = appSettings.crossmixDurationSeconds,
                smartTransitions = appSettings.crossmixSmartTransitions,
                beatMixing = appSettings.crossmixBeatMixing,
            )
        )
        _settings.value = fromDataStore
        jsonStore.putJson(STORE_KEY, fromDataStore)
        return fromDataStore
    }

    suspend fun update(transform: (CrossmixSettings) -> CrossmixSettings) {
        val next = normalize(transform(_settings.value))
        _settings.value = next
        jsonStore.putJson(STORE_KEY, next)
        syncToDataStore(next)
    }

    suspend fun setCrossfadeEnabled(enabled: Boolean) =
        update { it.copy(crossfadeEnabled = enabled) }

    suspend fun setDurationSeconds(seconds: Float) =
        update { it.copy(durationSeconds = seconds) }

    suspend fun setSmartTransitions(enabled: Boolean) =
        update { it.copy(smartTransitions = enabled) }

    suspend fun setBeatMixing(enabled: Boolean) =
        update { it.copy(beatMixing = enabled) }

    private fun normalize(s: CrossmixSettings): CrossmixSettings =
        s.copy(
            durationSeconds = s.durationSeconds.coerceIn(
                AppDefaults.CROSSMIX_MIN_DURATION_SECONDS,
                AppDefaults.CROSSMIX_MAX_DURATION_SECONDS,
            )
        )

    private suspend fun syncToDataStore(s: CrossmixSettings) {
        settingsRepository.updateCrossfadeEnabled(s.crossfadeEnabled)
        settingsRepository.updateCrossmixDurationSeconds(s.durationSeconds)
        settingsRepository.updateCrossmixSmartTransitions(s.smartTransitions)
        settingsRepository.updateCrossmixBeatMixing(s.beatMixing)
    }
}

typealias CrossmixSettingsNotifier = CrossmixSettingsRepository
