package com.looper.music.ui.shell.musicbar

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch

fun fluidPanelRadius(progress: Float, collapsedRadius: Dp = 33.dp): Dp {
    val p = progress.coerceIn(0f, 1f)
    return collapsedRadius * (1f - p)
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

/**
 * Hero-artwork transition overlay:
 * Keeps the expanded Now Playing screen at fixed `fillMaxSize()` (zero relayout or blur
 * recomputation) and smoothly fades it while ONLY the crisp unblurred artwork resizes
 * between the mini-player thumbnail and the full-screen Now Playing artwork bounds.
 */
@Composable
fun FluidPlayerOverlay(
    state: FluidPlayerState,
    enabled: Boolean,
    rootWidthPx: Float,
    rootHeightPx: Float,
    rootTopLeftInRoot: androidx.compose.ui.geometry.Offset,
    artworkModel: Any?,
    miniArtCornerRadius: Dp,
    expandedContent: @Composable (progress: Float) -> Unit,
) {
    val p = state.expandProgress.value.coerceIn(0f, 1f)
    if (p <= 0.001f || rootWidthPx <= 1f || rootHeightPx <= 1f) return

    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val velocityTracker = remember { VelocityTracker() }

    val dragModifier = if (enabled) {
        Modifier.pointerInput(state, rootHeightPx) {
            detectVerticalDragGestures(
                onDragStart = {
                    state.isDragging = true
                    velocityTracker.resetTracking()
                },
                onVerticalDrag = { change, dragAmount ->
                    velocityTracker.addPosition(change.uptimeMillis, change.position)
                    val delta = -dragAmount / (rootHeightPx * 0.50f).coerceAtLeast(1f)
                    scope.launch {
                        state.expandProgress.snapTo((state.expandProgress.value + delta).coerceIn(0f, 1f))
                    }
                },
                onDragEnd = {
                    state.isDragging = false
                    val vy = velocityTracker.calculateVelocity().y
                    val current = state.expandProgress.value
                    val shouldExpand = when {
                        vy > 550f -> false
                        vy < -550f -> true
                        else -> current > 0.65f
                    }
                    scope.launch {
                        if (shouldExpand) state.expand() else state.collapse()
                    }
                },
                onDragCancel = {
                    state.isDragging = false
                    scope.launch {
                        if (state.expandProgress.value > 0.65f) state.expand() else state.collapse()
                    }
                },
            )
        }
    } else {
        Modifier
    }

    val expandedAlpha = if (p >= kFluidHandoff) 1f else ((p - 0.12f) / 0.48f).coerceIn(0f, 1f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(dragModifier),
    ) {
        if (expandedAlpha > 0.005f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = expandedAlpha },
            ) {
                expandedContent(p)
            }
        }

        if (p < kFluidHandoff && artworkModel != null) {
            val anchor = state.artworkAnchorRect
            val fallbackSizePx = with(density) { 47.dp.toPx() }
            val fallbackLeftPx = with(density) { 26.dp.toPx() }
            val fallbackBottomPx = with(density) { 106.dp.toPx() }

            val startArt = if (anchor != null && anchor.width > 4f && anchor.height > 4f) {
                Rect(
                    left = anchor.left - rootTopLeftInRoot.x,
                    top = anchor.top - rootTopLeftInRoot.y,
                    right = anchor.right - rootTopLeftInRoot.x,
                    bottom = anchor.bottom - rootTopLeftInRoot.y,
                )
            } else {
                Rect(
                    left = fallbackLeftPx,
                    top = (rootHeightPx - fallbackBottomPx - fallbackSizePx).coerceAtLeast(0f),
                    right = fallbackLeftPx + fallbackSizePx,
                    bottom = (rootHeightPx - fallbackBottomPx).coerceAtLeast(fallbackSizePx),
                )
            }

            val targetArtH = (rootHeightPx * (507f / 874f)).coerceAtLeast(1f)
            val targetArtW = rootWidthPx.coerceAtLeast(1f)
            val startScaleX = (startArt.width / targetArtW).coerceIn(0.05f, 1f)
            val startScaleY = (startArt.height / targetArtH).coerceIn(0.05f, 1f)
            val heroCorner = lerp(miniArtCornerRadius, 0.dp, p)
            val heroAlpha = (1f - ((p - 0.78f) / 0.22f).coerceIn(0f, 1f))

            if (heroAlpha > 0.005f) {
                AsyncImage(
                    model = artworkModel,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .width(with(density) { targetArtW.toDp() })
                        .height(with(density) { targetArtH.toDp() })
                        .graphicsLayer {
                            translationX = startArt.left * (1f - p)
                            translationY = startArt.top * (1f - p)
                            scaleX = startScaleX + (1f - startScaleX) * p
                            scaleY = startScaleY + (1f - startScaleY) * p
                            transformOrigin = TransformOrigin(0f, 0f)
                            shape = RoundedCornerShape(heroCorner)
                            clip = true
                            alpha = heroAlpha
                        },
                )
            }
        }
    }
}
