package com.looper.music.playback.dsp

import com.looper.music.core.preferences.AppJsonStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 1:1 port of `CustomEqPresets` (`lib/features/playback/presentation/providers/equalizer/equalizer_notifier.dart`).
 * Persisted in [AppJsonStore] under `custom_eq_presets`.
 */
@Singleton
class CustomEqPresets @Inject constructor(
    private val jsonStore: AppJsonStore,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val _presets = MutableStateFlow<List<CustomEqPreset>>(emptyList())
    val presets: StateFlow<List<CustomEqPreset>> = _presets.asStateFlow()

    suspend fun load() = withContext(Dispatchers.IO) {
        val raw = jsonStore.getString(AppJsonStore.Keys.CUSTOM_EQ_PRESETS) ?: return@withContext
        val decoded = runCatching { json.decodeFromString<List<CustomEqPreset>>(raw) }.getOrNull() ?: return@withContext
        _presets.value = decoded
    }

    suspend fun save(name: String, gains: List<Double>) = withContext(Dispatchers.IO) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return@withContext
        val updated = _presets.value.filterNot { it.name.equals(trimmed, ignoreCase = true) } +
            CustomEqPreset(name = trimmed, gains = gains)
        _presets.value = updated
        jsonStore.putString(AppJsonStore.Keys.CUSTOM_EQ_PRESETS, json.encodeToString(updated))
    }

    suspend fun delete(name: String) = withContext(Dispatchers.IO) {
        val updated = _presets.value.filterNot { it.name.equals(name, ignoreCase = true) }
        _presets.value = updated
        jsonStore.putString(AppJsonStore.Keys.CUSTOM_EQ_PRESETS, json.encodeToString(updated))
    }
}
