package com.looper.music

import androidx.compose.material3.SnackbarHostState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Global [SnackbarHostState] holder (equivalent to Flutter's `scaffoldMessengerKey`).
 */
object AppScaffoldMessenger {
    val snackbarHostState: SnackbarHostState = SnackbarHostState()
}

/**
 * Whether the app is currently in overlay mode (e.g. QuickPlay / mini-overlay).
 */
class OverlayMode {
    private val _state = MutableStateFlow(false)
    val state: StateFlow<Boolean> = _state.asStateFlow()

    val value: Boolean get() = _state.value

    fun set(value: Boolean) {
        _state.value = value
    }
}

/**
 * Whether at least one of the audio/storage/notification permissions was already granted
 * as of app startup — read by [ForceWelcome] so its initial value is derived without
 * needing manual overrides.
 */
class StartupPermissionsGranted(
    @Volatile var granted: Boolean = true,
)

/**
 * Gates whether the Welcome/onboarding flow is forced on startup when permissions were
 * not yet granted.
 */
class ForceWelcome(
    startupPermissionsGranted: StartupPermissionsGranted,
) {
    private val _state = MutableStateFlow(!startupPermissionsGranted.granted)
    val state: StateFlow<Boolean> = _state.asStateFlow()

    val value: Boolean get() = _state.value

    fun set(value: Boolean) {
        _state.value = value
    }

    fun syncFromPermissions(permissionsGranted: Boolean) {
        _state.value = !permissionsGranted
    }
}
