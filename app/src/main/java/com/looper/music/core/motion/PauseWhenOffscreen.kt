package com.looper.music.core.motion

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot

/**
 * Ambient flag indicating whether decorative/looping animations inside the current subtree
 * should keep ticking (`true` when visible on screen and not frozen by [FreezeWhileMoving]).
 */
val LocalAnimationActive = compositionLocalOf { true }

/**
 * Tracks whether the laid-out element overlaps the root viewport / window bounds and reports
 * visibility changes via [onVisibilityChanged].
 */
fun Modifier.pauseWhenOffscreen(
    onVisibilityChanged: (Boolean) -> Unit,
): Modifier = this.onGloballyPositioned { coords ->
    if (!coords.isAttached) {
        onVisibilityChanged(false)
        return@onGloballyPositioned
    }
    val root = coords.findRootCoordinates()
    val rw = root.size.width.toFloat()
    val rh = root.size.height.toFloat()
    val visible = if (rw > 0f && rh > 0f) {
        val pos = coords.positionInRoot()
        val mine = Rect(
            left = pos.x,
            top = pos.y,
            right = pos.x + coords.size.width.toFloat(),
            bottom = pos.y + coords.size.height.toFloat(),
        )
        val viewport = Rect(0f, 0f, rw, rh)
        mine.overlaps(viewport)
    } else {
        !coords.boundsInWindow().isEmpty
    }
    onVisibilityChanged(visible)
}

/**
 * Pauses decorative animations inside [content] (via [LocalAnimationActive]) while the
 * composable is scrolled out of the viewport, and isolates its layer with
 * [CompositingStrategy.Offscreen] when offscreen / [CompositingStrategy.Auto] when visible.
 */
@Composable
fun PauseWhenOffscreen(
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable (isVisible: Boolean) -> Unit,
) {
    var visible by remember { mutableStateOf(true) }
    val parentActive = LocalAnimationActive.current
    val effectiveActive = parentActive && (!enabled || visible)

    Box(
        modifier = modifier.then(
            if (enabled) {
                Modifier.pauseWhenOffscreen { isVis ->
                    if (visible != isVis) visible = isVis
                }
            } else {
                Modifier
            },
        ),
    ) {
        CompositionLocalProvider(LocalAnimationActive provides effectiveActive) {
            content(visible)
        }
    }
}

/**
 * Overload of [PauseWhenOffscreen] for callers that read [LocalAnimationActive] directly.
 */
@Composable
fun PauseWhenOffscreen(
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    PauseWhenOffscreen(modifier = modifier, enabled = enabled) { _ ->
        content()
    }
}

/**
 * Flattens [content] into an offscreen graphics layer while [moving] is `true` and pauses
 * [LocalAnimationActive] (`!moving && tickerEnabled`), so scrolling or moving heavy subtrees
 * avoids per-frame blur or animation invalidation overhead.
 */
@Composable
fun FreezeWhileMoving(
    moving: Boolean,
    tickerEnabled: Boolean = true,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val parentActive = LocalAnimationActive.current
    val effectiveActive = parentActive && !moving && tickerEnabled
    Box(
        modifier = modifier.graphicsLayer {
            compositingStrategy = if (moving) {
                CompositingStrategy.Offscreen
            } else {
                CompositingStrategy.Auto
            }
        },
    ) {
        CompositionLocalProvider(LocalAnimationActive provides effectiveActive) {
            content()
        }
    }
}
