package com.looper.music.ui.screens.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.unit.dp
import com.looper.music.core.theme.AppCurves
import com.looper.music.core.theme.AppDurations
import com.looper.music.core.utils.Motion
import com.looper.music.platform.TouchHaptics
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

/** Damped wobble for the settle: 0 at t=0, rings twice, dies out. */
fun holdJelly(t: Float): Float = exp(-4.5f * t) * sin(t * PI.toFloat() * 4.5f)

/**
 * The page's swell: a slight dip toward the finger while holding, then a
 * small rise and settle as the ripples spread, like a water surface.
 */
fun holdPageScale(hold: Float, bloom: Float): Float = if (bloom > 0f) {
    1f - 0.012f * (1f - (bloom / 0.15f).coerceIn(0f, 1f)) + 0.006f * holdJelly(bloom)
} else {
    1f - 0.012f * AppCurves.standard.transform(hold)
}

/**
 * The finger's thin ring for the 4 s reorder hold, then a water-drop ripple.
 *
 * [hold] 0..1: a thin ring around [origin] that fills clockwise.
 * [bloom] 0..1: after the hold fires, a drop lands on still water at
 * [origin]: a small splash, then thin rings spread out one after another,
 * fading as they travel.
 */
@Composable
fun HoldDrop(
    origin: Offset,
    hold: Float,
    bloom: Float,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val ringRadius = 30.dp.toPx()
        val inset = 4.dp.toPx()

        if (bloom <= 0f) {
            if (hold > 0f) {
                val appear = (hold / 0.1f).coerceIn(0f, 1f)
                // Tightens a little as it fills, like a drop gathering.
                val r = ringRadius - inset * AppCurves.easeIn.transform(hold)
                drawCircle(
                    color = Color.White.copy(alpha = 0.18f * appear),
                    radius = r,
                    center = origin,
                    style = Stroke(width = 1.5.dp.toPx()),
                )
                drawArc(
                    color = accent.copy(alpha = appear),
                    startAngle = -90f,
                    sweepAngle = 360f * hold,
                    useCenter = false,
                    topLeft = Offset(origin.x - r, origin.y - r),
                    size = Size(r * 2f, r * 2f),
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
                )
            }
            return@Canvas
        }

        val corners = listOf(
            Offset.Zero,
            Offset(size.width, 0f),
            Offset(0f, size.height),
            Offset(size.width, size.height),
        )
        val far = corners.maxOf { (it - origin).getDistance() }

        // The splash: the drop's impact point flashes and shrinks away.
        val splash = (1f - bloom / 0.18f).coerceIn(0f, 1f)
        if (splash > 0f) {
            drawCircle(
                brush = Brush.radialGradient(
                    0f to Color.White.copy(alpha = 0.55f * splash),
                    0.6f to accent.copy(alpha = 0.35f * splash),
                    1f to accent.copy(alpha = 0f),
                    center = origin,
                    radius = ringRadius,
                ),
                radius = (ringRadius - inset) * splash,
                center = origin,
            )
        }

        val ripples = 4
        val rippleGap = 0.11f
        for (i in 0 until ripples) {
            val start = i * rippleGap
            val span = 1f - start
            val t = ((bloom - start) / span).coerceIn(0f, 1f)
            if (t <= 0f || t >= 1f) continue
            // Ripples slow as they spread; later ones are weaker and don't
            // travel as far, as on real water.
            val reach = far * (1f - 0.12f * i)
            val r = (ringRadius - inset) + (reach - ringRadius) * AppCurves.standard.transform(t)
            val strength = (1f - i * 0.2f) * (1f - t).pow(1.4f)
            val widthPx = (2.2f - 1.2f * t).dp.toPx()

            // A bright crest with a soft trough just inside it.
            val troughR = (r - widthPx * 2f).coerceAtLeast(0f)
            if (troughR > 0f) {
                drawCircle(
                    color = accent.copy(alpha = 0.10f * strength),
                    radius = troughR,
                    center = origin,
                    style = Stroke(width = widthPx * 3f),
                )
            }
            drawCircle(
                color = lerp(accent, Color.White, 0.35f).copy(alpha = 0.9f * strength),
                radius = r,
                center = origin,
                style = Stroke(width = widthPx),
            )
        }
    }
}

@Composable
fun HoldBloom(
    enabled: Boolean = true,
    isScrolling: Boolean = false,
    onTriggered: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val accent = MaterialTheme.colorScheme.primary
    val touchSlop = LocalViewConfiguration.current.touchSlop
    val reducedMotion = Motion.reducedOf()

    val currentEnabled by rememberUpdatedState(enabled)
    val currentScrolling by rememberUpdatedState(isScrolling)
    val currentOnTriggered by rememberUpdatedState(onTriggered)

    var dropAt by remember { mutableStateOf(Offset.Zero) }
    val holdProgress = remember { Animatable(0f) }
    val bloomProgress = remember { Animatable(0f) }
    var activeJob by remember { mutableStateOf<Job?>(null) }

    fun cancelHold() {
        activeJob?.cancel()
        activeJob = null
        if (bloomProgress.isRunning) return
        if (holdProgress.value > 0f || holdProgress.isRunning) {
            scope.launch {
                holdProgress.stop()
                if (holdProgress.value > 0f) {
                    holdProgress.animateTo(
                        targetValue = 0f,
                        animationSpec = tween(
                            durationMillis = AppDurations.medium1,
                            easing = AppCurves.standard,
                        ),
                    )
                }
            }
        }
    }

    LaunchedEffect(enabled, isScrolling) {
        if (!enabled || isScrolling) cancelHold()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(touchSlop) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (!currentEnabled || currentScrolling || bloomProgress.isRunning) {
                        return@awaitEachGesture
                    }
                    dropAt = down.position
                    var triggered = false
                    activeJob?.cancel()
                    activeJob = scope.launch {
                        delay(1000L) // 1s
                        if (!currentEnabled || currentScrolling) return@launch
                        launch {
                            holdProgress.snapTo(0f)
                            holdProgress.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(durationMillis = 3000, easing = LinearEasing),
                            )
                        }
                        delay(1000L) // 2s
                        if (!currentEnabled || currentScrolling) return@launch
                        TouchHaptics.tick(view)
                        delay(1000L) // 3s
                        if (!currentEnabled || currentScrolling) return@launch
                        TouchHaptics.tick(view)
                        delay(1000L) // 4s
                        if (!currentEnabled || currentScrolling) return@launch
                        triggered = true
                        TouchHaptics.success(view)

                        if (reducedMotion) {
                            holdProgress.snapTo(0f)
                            currentOnTriggered()
                        } else {
                            var swapped = false
                            bloomProgress.snapTo(0f)
                            bloomProgress.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(durationMillis = 1100, easing = LinearEasing),
                            ) {
                                if (!swapped && value >= 0.12f) {
                                    swapped = true
                                    currentOnTriggered()
                                }
                            }
                            if (!swapped) currentOnTriggered()
                            holdProgress.snapTo(0f)
                            bloomProgress.snapTo(0f)
                        }
                    }

                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val pressed = event.changes.filter { it.pressed }
                        val movedFar = pressed.any {
                            (it.position - down.position).getDistance() > touchSlop
                        }
                        if (pressed.isEmpty() || pressed.size > 1 || movedFar || currentScrolling || !currentEnabled) {
                            if (!triggered) cancelHold()
                            break
                        }
                    }
                }
            },
    ) {
        val hold = holdProgress.value
        val bloom = bloomProgress.value
        val scale = holdPageScale(hold, bloom)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    transformOrigin = TransformOrigin(0f, 0f)
                    scaleX = scale
                    scaleY = scale
                    translationX = (1f - scale) * dropAt.x
                    translationY = (1f - scale) * dropAt.y
                },
        ) {
            content()
        }

        if (hold > 0f || bloom > 0f) {
            HoldDrop(
                origin = dropAt,
                hold = hold,
                bloom = bloom,
                accent = accent,
            )
        }
    }
}
