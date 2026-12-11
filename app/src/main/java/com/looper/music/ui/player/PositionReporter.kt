package com.looper.music.ui.player

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned

/**
 * 1:1 port of `PositionReporter` (`lib/ui/android/player/expanded/position_reporter.dart`).
 * Reports the child's bounds relative to [ancestorCoordinates] (or root if null) for FluidPlayerMotion.
 */
@Composable
fun PositionReporter(
    onPositionChanged: (Rect) -> Unit,
    modifier: Modifier = Modifier,
    ancestorCoordinates: LayoutCoordinates? = null,
    expandProgress: Float = 0f,
    enableSlideGesture: Boolean = true,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier.onGloballyPositioned { coords ->
            if (!coords.isAttached) return@onGloballyPositioned
            if (enableSlideGesture && expandProgress > 0.01f && expandProgress < 0.85f) {
                return@onGloballyPositioned
            }
            val rect = if (ancestorCoordinates != null && ancestorCoordinates.isAttached) {
                ancestorCoordinates.localBoundingBoxOf(coords, clipBounds = false)
            } else {
                coords.boundsInRoot()
            }
            onPositionChanged(rect)
        },
    ) {
        content()
    }
}
