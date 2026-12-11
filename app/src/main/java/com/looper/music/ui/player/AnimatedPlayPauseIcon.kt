package com.looper.music.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import com.looper.music.core.theme.AppCurves
import com.looper.music.core.theme.AppIcons
import com.looper.music.core.theme.LooperAssetIcon

/**
 * 1:1 port of `AnimatedPlayPauseIcon` (`lib/ui/widgets/player/animated_play_pause_icon.dart`).
 * Cross-fades and scales (0.6 -> 1.0) between [AppIcons.play] and [AppIcons.pause].
 */
@Composable
fun AnimatedPlayPauseIcon(
    isPlaying: Boolean,
    size: Dp,
    color: Color,
    durationMs: Int = 300,
    modifier: Modifier = Modifier,
) {
    AnimatedContent(
        targetState = isPlaying,
        transitionSpec = {
            (fadeIn(tween(durationMs, easing = AppCurves.overshoot)) +
                scaleIn(tween(durationMs, easing = AppCurves.overshoot), initialScale = 0.6f))
                .togetherWith(
                    fadeOut(tween(durationMs, easing = AppCurves.easeIn)) +
                        scaleOut(tween(durationMs, easing = AppCurves.easeIn), targetScale = 0.6f),
                )
        },
        label = "animatedPlayPauseIcon",
        modifier = modifier,
    ) { playing ->
        LooperAssetIcon(
            assetPath = if (playing) AppIcons.pause else AppIcons.play,
            contentDescription = if (playing) "Pause" else "Play",
            tint = color,
            size = size,
        )
    }
}

/**
 * 1:1 port of `AnimatedTransportIcon` (`lib/ui/widgets/player/animated_play_pause_icon.dart`).
 * Press pulse (1.0 -> 0.78 over 35%, 0.78 -> 1.0 over 65% with overshoot) replayed when [triggerKey] changes.
 */
@Composable
fun AnimatedTransportIcon(
    asset: String,
    size: Dp,
    color: Color,
    triggerKey: Any?,
    durationMs: Int = 280,
    contentDescription: String? = null,
    modifier: Modifier = Modifier,
) {
    val scale = remember { Animatable(1f) }
    val initialized = remember { mutableListOf(false) }

    LaunchedEffect(triggerKey) {
        if (!initialized[0]) {
            initialized[0] = true
            return@LaunchedEffect
        }
        val downMs = (durationMs * 0.35f).toInt().coerceAtLeast(1)
        val upMs = (durationMs * 0.65f).toInt().coerceAtLeast(1)
        scale.animateTo(0.78f, tween(downMs, easing = AppCurves.easeOut))
        scale.animateTo(1.0f, tween(upMs, easing = AppCurves.overshoot))
    }

    Box(
        modifier = modifier.graphicsLayer {
            scaleX = scale.value
            scaleY = scale.value
        },
        contentAlignment = Alignment.Center,
    ) {
        LooperAssetIcon(
            assetPath = asset,
            contentDescription = contentDescription,
            tint = color,
            size = size,
        )
    }
}
