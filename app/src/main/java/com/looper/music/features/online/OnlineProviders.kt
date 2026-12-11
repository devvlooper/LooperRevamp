package com.looper.music.features.online

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 1:1 port of `OnlineStatusNotifier` (`online_providers.dart`).
 */
@Singleton
class OnlineStatusNotifier @Inject constructor() {
    private val _status = MutableStateFlow(OnlineStatus.Online)
    val status: StateFlow<OnlineStatus> = _status.asStateFlow()

    fun set(next: OnlineStatus) {
        _status.value = next
    }
}

/**
 * 1:1 port of `OnlineHomeState` (`online_providers.dart`).
 */
@Immutable
data class OnlineHomeState(
    val loading: Boolean = false,
    val forYou: List<OnlineSong> = emptyList(),
    val shelves: List<OnlineShelf> = emptyList(),
    val moods: List<OnlineMood> = emptyList(),
    val error: String? = null,
)

/**
 * 1:1 port of `OnlineHomeNotifier` (`online_providers.dart`).
 */
@Singleton
class OnlineHomeNotifier @Inject constructor() {
    private val _state = MutableStateFlow(OnlineHomeState())
    val state: StateFlow<OnlineHomeState> = _state.asStateFlow()

    fun update(next: OnlineHomeState) {
        _state.value = next
    }
}

/**
 * 1:1 port of `OnlineSearchState` (`online_providers.dart`).
 */
@Immutable
data class OnlineSearchState(
    val query: String = "",
    val loading: Boolean = false,
    val songs: List<OnlineSong> = emptyList(),
    val artists: List<OnlineCollection> = emptyList(),
    val albums: List<OnlineCollection> = emptyList(),
    val playlists: List<OnlineCollection> = emptyList(),
    val continuation: String? = null,
)

/**
 * 1:1 port of `OnlineSearchNotifier` (`online_providers.dart`).
 */
@Singleton
class OnlineSearchNotifier @Inject constructor() {
    private val _state = MutableStateFlow(OnlineSearchState())
    val state: StateFlow<OnlineSearchState> = _state.asStateFlow()

    fun update(next: OnlineSearchState) {
        _state.value = next
    }
}

/**
 * 1:1 port of `OnlineArtistForYou` (`online_providers.dart`).
 */
@Immutable
data class OnlineArtistForYou(
    val name: String,
    val browseId: String,
    val thumbnail: String? = null,
)

/**
 * 1:1 port of `AccountDataRevisionNotifier` (`online_providers.dart`).
 */
@Singleton
class AccountDataRevisionNotifier @Inject constructor() {
    private val _revision = MutableStateFlow(0)
    val revision: StateFlow<Int> = _revision.asStateFlow()

    fun bump() {
        _revision.value += 1
    }
}
