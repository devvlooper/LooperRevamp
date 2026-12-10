package com.looper.music.core.motion

import android.content.Context
import android.view.View
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import com.looper.music.platform.TouchHaptics
import com.looper.music.platform.showHapticSnackbar

/**
 * Companion helper matching Dart's `HapticSnackBar` extension on `ScaffoldMessengerState`:
 * dismisses any active snackbar before showing the next so haptic feedback and visual toast
 * fire on the exact same frame.
 *
 * For Compose hosts/controllers, see `HapticSnackbarHost` and `HapticSnackbarController`
 * in `com.looper.music.platform`.
 */
object HapticSnackBar {
    suspend fun show(
        hostState: SnackbarHostState,
        context: Context,
        message: String,
        haptic: (Context, View?, Int) -> Unit = TouchHaptics::light,
        view: View? = null,
        strength: Int = TouchHaptics.strength,
        actionLabel: String? = null,
        withDismissAction: Boolean = false,
        duration: SnackbarDuration = SnackbarDuration.Short,
    ): SnackbarResult = hostState.showHapticSnackbar(
        context = context,
        message = message,
        haptic = haptic,
        view = view,
        strength = strength,
        actionLabel = actionLabel,
        withDismissAction = withDismissAction,
        duration = duration,
    )
}
