package com.looper.music.core.motion

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import com.looper.music.core.theme.AppCurves
import com.looper.music.core.theme.AppDurations
import com.looper.music.core.theme.AppMotion
import kotlin.math.roundToInt

/**
 * GPU-only subtle tactile press zoom feedback (`graphicsLayer` scale down/up).
 * Never consumes pointer events so `clickable`, swipe gestures, and list scrolling stay intact.
 */
fun Modifier.subtlePressScale(
    pressedScale: Float = 0.965f,
    enabled: Boolean = true,
): Modifier = composed {
    if (!enabled || AppMotion.isReducedMotion()) {
        return@composed this
    }
    var isPressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = 0.84f,
            stiffness = 620f,
        ),
        label = "subtlePressScale",
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .pointerInput(enabled) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                isPressed = true
                try {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.changes.all { !it.pressed || it.isConsumed }) {
                            break
                        }
                    }
                } finally {
                    isPressed = false
                }
            }
        }
}

/**
 * Reusable subtle zoom + fade transition for changing UI elements cleanly without relayout lag.
 */
fun subtleZoomTransform(
    reducedMotion: Boolean = false,
    durationMs: Int = AppDurations.Medium1,
    enterScale: Float = 0.965f,
    exitScale: Float = 1.025f,
): ContentTransform {
    if (reducedMotion) {
        return fadeIn(tween(AppDurations.Short2)) togetherWith fadeOut(tween(AppDurations.Short2))
    }
    val enterMs = durationMs
    val exitMs = (durationMs * 0.72f).roundToInt().coerceAtLeast(90)
    return (fadeIn(
        animationSpec = tween(durationMillis = enterMs, easing = AppCurves.emphasized),
    ) + scaleIn(
        animationSpec = tween(durationMillis = enterMs, easing = AppCurves.emphasized),
        initialScale = enterScale,
    )) togetherWith (fadeOut(
        animationSpec = tween(durationMillis = exitMs, easing = AppCurves.exit),
    ) + scaleOut(
        animationSpec = tween(durationMillis = exitMs, easing = AppCurves.exit),
        targetScale = exitScale,
    ))
}

@Composable
fun <T> SubtleZoomSwap(
    targetState: T,
    modifier: Modifier = Modifier,
    durationMs: Int = AppDurations.Medium1,
    enterScale: Float = 0.965f,
    exitScale: Float = 1.025f,
    contentKey: (T) -> Any? = { it },
    label: String = "SubtleZoomSwap",
    content: @Composable (T) -> Unit,
) {
    val reduced = AppMotion.isReducedMotion()
    AnimatedContent(
        targetState = targetState,
        modifier = modifier,
        contentKey = contentKey,
        transitionSpec = {
            subtleZoomTransform(
                reducedMotion = reduced,
                durationMs = durationMs,
                enterScale = enterScale,
                exitScale = exitScale,
            )
        },
        label = label,
    ) { state ->
        content(state)
    }
}

/**
 * Gentle slide + fade swap for changing track titles, artists, and active lyrics metadata.
 */
@Composable
fun <T> SubtleElementChange(
    targetState: T,
    modifier: Modifier = Modifier,
    durationMs: Int = AppDurations.Short4,
    contentKey: (T) -> Any? = { it },
    label: String = "SubtleElementChange",
    content: @Composable (T) -> Unit,
) {
    val reduced = AppMotion.isReducedMotion()
    AnimatedContent(
        targetState = targetState,
        modifier = modifier,
        contentKey = contentKey,
        transitionSpec = {
            if (reduced) {
                fadeIn(tween(AppDurations.Short2)) togetherWith fadeOut(tween(AppDurations.Short2))
            } else {
                (fadeIn(tween(durationMs, easing = AppCurves.emphasized)) +
                    slideInVertically(tween(durationMs, easing = AppCurves.emphasized)) { (it * 0.25f).roundToInt() }) togetherWith
                    (fadeOut(tween((durationMs * 0.7f).roundToInt(), easing = AppCurves.exit)) +
                        slideOutVertically(tween((durationMs * 0.7f).roundToInt(), easing = AppCurves.exit)) { -(it * 0.25f).roundToInt() })
            }
        },
        label = label,
    ) { state ->
        content(state)
    }
}
