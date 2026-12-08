package com.looper.music.ui.shell.musicbar

import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

fun fluidPanelRadius(progress: Float, collapsedRadius: Dp = 33.dp): Dp {
    val p = progress.coerceIn(0f, 1f)
    if (p <= 0.94f) return collapsedRadius
    val t = ((p - 0.94f) / 0.06f).coerceIn(0f, 1f)
    return collapsedRadius * (1f - t)
}

fun fluidSectionAlpha(progress: Float, start: Float, end: Float): Float {
    val span = (end - start).coerceAtLeast(0.001f)
    return ((progress - start) / span).coerceIn(0f, 1f)
}

@Composable
fun Modifier.fluidSectionReveal(
    progress: Float,
    start: Float,
    end: Float,
    slideDp: Dp = 48.dp,
): Modifier {
    val t = fluidSectionAlpha(progress, start, end)
    val slidePx = with(LocalDensity.current) { slideDp.toPx() }
    return this.graphicsLayer {
        alpha = t
        translationY = slidePx * (1f - t)
    }
}

@Composable
fun FluidPlayerMotion(
    state: FluidPlayerState,
    enabled: Boolean,
    collapsedRadius: Dp = 33.dp,
    miniContent: @Composable () -> Unit,
    expandedContent: @Composable (progress: Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val screenHeightPx = with(LocalDensity.current) {
        LocalConfiguration.current.screenHeightDp.dp.toPx().coerceAtLeast(1f)
    }
    val p = state.expandProgress.value.coerceIn(0f, 1f)

    if (!enabled) {
        if (state.isExpanded) {
            Box(modifier = modifier.fillMaxSize()) {
                expandedContent(1f)
            }
        } else {
            Box(modifier = modifier) {
                miniContent()
            }
        }
        return
    }

    val dragModifier = Modifier.pointerInput(state) {
        detectVerticalDragGestures(
            onDragStart = { state.isDragging = true },
            onVerticalDrag = { _, dragAmount ->
                val delta = -dragAmount / screenHeightPx
                scope.launch {
                    state.expandProgress.snapTo((state.expandProgress.value + delta).coerceIn(0f, 1f))
                }
            },
            onDragEnd = {
                state.isDragging = false
                scope.launch {
                    if (state.expandProgress.value > 0.32f) state.expand() else state.collapse()
                }
            },
            onDragCancel = {
                state.isDragging = false
                scope.launch {
                    if (state.expandProgress.value > 0.32f) state.expand() else state.collapse()
                }
            },
        )
    }

    Box(
        modifier = modifier
            .then(dragModifier)
            .clip(RoundedCornerShape(fluidPanelRadius(p, collapsedRadius))),
    ) {
        if (p < kFluidHandoff) {
            Box(
                modifier = Modifier.graphicsLayer {
                    alpha = (1f - (p / 0.25f)).coerceIn(0f, 1f)
                },
            ) {
                miniContent()
            }
        }
        if (p > 0.001f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = p },
            ) {
                expandedContent(p)
            }
        }
    }
}
