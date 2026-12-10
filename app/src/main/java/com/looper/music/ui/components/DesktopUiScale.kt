package com.looper.music.ui.components

import androidx.compose.runtime.Composable

/**
 * Android pass-through counterpart of `desktop_ui_scale.dart` (desktop-only UI scaling is
 * out of scope on Android per Doc 00/05).
 */
@Composable
fun DesktopUiScale(content: @Composable () -> Unit) {
    content()
}
