package com.looper.music.ui.lyrics

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.looper.music.core.theme.AppCurves
import com.looper.music.core.theme.AppMotion

/**
 * 1:1 port of `LyricsEntrance` (`lib/ui/android/player/lyrics/lyrics_route.dart`).
 * Fades and rises [distance] over the last 60% of the route entrance.
 */
@Composable
fun LyricsEntrance(
    distance: Dp = 24.dp,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val reducedMotion = AppMotion.isReducedMotion()
    if (reducedMotion) {
        Box(modifier = modifier) { content() }
        return
    }
    val distancePx = with(LocalDensity.current) { distance.toPx() }
    val progress = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 360, delayMillis = 160, easing = AppCurves.standard),
        )
    }

    Box(
        modifier = modifier.graphicsLayer {
            alpha = progress.value
            translationY = (1f - progress.value) * distancePx
        },
    ) {
        content()
    }
}

/**
 * 1:1 port of `SemanticsWhileStill` (`lib/ui/android/player/lyrics/lyrics_route.dart`).
 */
@Composable
fun SemanticsWhileStill(
    isAnimating: Boolean = false,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(modifier = modifier) {
        content()
    }
}
