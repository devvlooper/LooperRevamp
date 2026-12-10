package com.looper.music.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Drag-start listener wrapper matching `playlist_reorderable_listener.dart`
 * (800ms long-press drag delay on Android).
 */
object PlaylistReorderableListenerDefaults {
    const val DRAG_START_DELAY_MS: Long = 800L
}

@Composable
fun PlaylistReorderableListener(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(modifier = modifier) {
        content()
    }
}
