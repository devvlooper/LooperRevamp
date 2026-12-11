package com.looper.music.features.online

import com.looper.music.core.preferences.AppJsonStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 1:1 port of `Taste` (`lib/features/online/data/taste_store.dart`).
 */
@Serializable
data class Taste(
    val artists: List<String> = emptyList(),
    val genres: List<String> = emptyList(),
    val languages: List<String> = emptyList(),
)

/**
 * 1:1 port of `TasteNotifier` (`lib/features/online/data/taste_store.dart`).
 */
@Singleton
class TasteNotifier @Inject constructor(
    private val jsonStore: AppJsonStore,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val _state = MutableStateFlow(Taste())
    val state: StateFlow<Taste> = _state.asStateFlow()

    suspend fun load() = withContext(Dispatchers.IO) {
        val raw = jsonStore.getString(AppJsonStore.Keys.ONLINE_TASTE) ?: return@withContext
        val decoded = runCatching { json.decodeFromString<Taste>(raw) }.getOrNull() ?: return@withContext
        _state.value = decoded
    }

    suspend fun save(taste: Taste) = withContext(Dispatchers.IO) {
        _state.value = taste
        jsonStore.putString(AppJsonStore.Keys.ONLINE_TASTE, json.encodeToString(taste))
    }

    suspend fun clear() = withContext(Dispatchers.IO) {
        _state.value = Taste()
        jsonStore.remove(AppJsonStore.Keys.ONLINE_TASTE)
    }
}
