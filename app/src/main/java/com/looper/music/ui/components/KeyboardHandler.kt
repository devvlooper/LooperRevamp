package com.looper.music.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Hardware keyboard shortcut host matching `keyboard_handler.dart` (pass-through on Android
 * touch devices; hardware space/arrow shortcuts handled at the player/activity level).
 */
@Composable
fun KeyboardHandler(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(modifier = modifier) {
        content()
    }
}
