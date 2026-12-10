package com.looper.music.ui.welcome

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import com.looper.music.core.theme.AppCurves
import com.looper.music.core.theme.AppDurations
import com.looper.music.core.theme.rememberReducedMotion

/**
 * Brings [content] in after setup: it fades up from the setup's dark
 * background while settling from a slight zoom-out. Plays once when [play]
 * is true; otherwise (and afterwards) it is a pass-through that keeps
 * [content] mounted in the same place.
 */
@Composable
fun HomeReveal(
    play: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val reducedMotion = rememberReducedMotion()
    val progress = remember { Animatable(if (play && !reducedMotion) 0f else 1f) }

    LaunchedEffect(play, reducedMotion) {
        if (play && !reducedMotion) {
            progress.snapTo(0f)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = AppDurations.long3, // 550ms
                    easing = LinearEasing,
                ),
            )
        } else {
            progress.snapTo(1f)
        }
    }

    val raw = progress.value
    val fade = AppCurves.easeOut.transform(raw).coerceIn(0f, 1f)
    val zoom = AppCurves.standard.transform(raw)
    val scale = 0.96f + (0.04f * zoom)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(kSetupBg)
            .graphicsLayer {
                alpha = fade
                scaleX = scale
                scaleY = scale
            },
    ) {
        content()
    }
}

/**
 * Exit transition for [WelcomeScreen]: fades 1f -> 0f and scales 1.0f -> 1.04f
 * over 400ms using [AppCurves.exit].
 */
@Composable
fun SetupExitTransition(
    exiting: Boolean,
    onExited: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val reducedMotion = rememberReducedMotion()
    val progress = remember { Animatable(0f) }

    LaunchedEffect(exiting, reducedMotion) {
        if (exiting) {
            if (!reducedMotion) {
                progress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = AppDurations.medium4, // 400ms
                        easing = AppCurves.exit,
                    ),
                )
            }
            onExited()
        } else {
            progress.snapTo(0f)
        }
    }

    val p = progress.value
    val scale = 1.0f + (0.04f * p)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(kSetupBg),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = (1f - p).coerceIn(0f, 1f)
                    scaleX = scale
                    scaleY = scale
                },
        ) {
            content()
        }
    }
}
