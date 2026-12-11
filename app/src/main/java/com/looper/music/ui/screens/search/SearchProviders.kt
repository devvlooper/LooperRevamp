package com.looper.music.ui.screens.search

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
 * 1:1 port of `SearchQuery` (`lib/features/search/presentation/providers/search_providers.dart`).
 */
@Singleton
class SearchQuery @Inject constructor() {
    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    fun set(value: String) {
        _query.value = value
    }
}

/**
 * 1:1 port of `RecentSearches` (`lib/features/search/presentation/providers/search_providers.dart`).
 * Persisted in [AppJsonStore] under `recent_searches`, capped at 10 entries.
 */
@Singleton
class RecentSearches @Inject constructor(
    private val jsonStore: AppJsonStore,
) {
    companion object {
        private const val STORE_KEY = AppJsonStore.Keys.RECENT_SEARCHES
        private const val MAX_ENTRIES = 10
    }

    private val json = Json { ignoreUnknownKeys = true }
    private val _searches = MutableStateFlow<List<String>>(emptyList())
    val searches: StateFlow<List<String>> = _searches.asStateFlow()

    suspend fun load() = withContext(Dispatchers.IO) {
        val raw = jsonStore.getString(STORE_KEY) ?: return@withContext
        val decoded = runCatching { json.decodeFromString<List<String>>(raw) }.getOrNull() ?: return@withContext
        _searches.value = decoded.take(MAX_ENTRIES)
    }

    suspend fun add(query: String) = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext
        val updated = (listOf(trimmed) + _searches.value.filterNot { it.equals(trimmed, ignoreCase = true) })
            .take(MAX_ENTRIES)
        _searches.value = updated
        jsonStore.putString(STORE_KEY, json.encodeToString(updated))
    }

    suspend fun remove(query: String) = withContext(Dispatchers.IO) {
        val updated = _searches.value.filterNot { it == query }
        _searches.value = updated
        jsonStore.putString(STORE_KEY, json.encodeToString(updated))
    }

    suspend fun clear() = withContext(Dispatchers.IO) {
        _searches.value = emptyList()
        jsonStore.putString(STORE_KEY, json.encodeToString(emptyList<String>()))
    }
}
