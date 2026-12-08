package com.looper.music.ui.screens.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import com.looper.music.platform.TouchHaptics
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun HoldBloom(
    enabled: Boolean = true,
    onTriggered: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val accent = MaterialTheme.colorScheme.primary

    var touchPoint by remember { mutableStateOf<Offset?>(null) }
    var showRing by remember { mutableStateOf(false) }
    var isHolding by remember { mutableStateOf(false) }
    val ringProgress = remember { Animatable(0f) }
    val bloomProgress = remember { Animatable(0f) }
    var showBloom by remember { mutableStateOf(false) }

    val pageScale by animateFloatAsState(
        targetValue = if (showRing) 0.988f else 1f,
        animationSpec = tween(durationMillis = 250),
        label = "holdBloomScale",
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                scaleX = pageScale
                scaleY = pageScale
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    touchPoint = down.position
                    isHolding = true
                    var holdJob: Job? = scope.launch {
                        delay(1000L)
                        if (!isHolding) return@launch
                        showRing = true
                        ringProgress.snapTo(0f)
                        launch {
                            ringProgress.animateTo(1f, animationSpec = tween(durationMillis = 3000))
                        }
                        delay(1000L) // 2s
                        if (isHolding) TouchHaptics.tick(view)
                        delay(1000L) // 3s
                        if (isHolding) TouchHaptics.tick(view)
                        delay(1000L) // 4s
                        if (isHolding) {
                            TouchHaptics.success(view)
                            showRing = false
                            showBloom = true
                            bloomProgress.snapTo(0f)
                            onTriggered()
                            bloomProgress.animateTo(1f, animationSpec = tween(durationMillis = 1100))
                            showBloom = false
                        }
                    }

                    while (true) {
                        val event = awaitPointerEvent()
                        val anyPressed = event.changes.any { it.pressed }
                        val movedFar = event.changes.any { (it.position - down.position).getDistance() > 24f }
                        if (!anyPressed || movedFar) {
                            isHolding = false
                            showRing = false
                            holdJob?.cancel()
                            break
                        }
                    }
                }
            },
    ) {
        content()

        val pt = touchPoint
        if ((showRing || showBloom) && pt != null) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                if (showRing) {
                    val radius = 38f
                    drawArc(
                        color = accent,
                        startAngle = -90f,
                        sweepAngle = 360f * ringProgress.value,
                        useCenter = false,
                        topLeft = Offset(pt.x - radius, pt.y - radius),
                        size = Size(radius * 2f, radius * 2f),
                        style = Stroke(width = 6f, cap = StrokeCap.Round),
                    )
                }
                if (showBloom) {
                    val maxR = size.maxDimension * 0.95f
                    repeat(4) { wave ->
                        val waveOffset = (bloomProgress.value - wave * 0.14f).coerceIn(0f, 1f)
                        if (waveOffset > 0f) {
                            val r = maxR * waveOffset
                            val alpha = (1f - waveOffset) * 0.35f
                            drawCircle(
                                color = accent.copy(alpha = alpha),
                                radius = r,
                                center = pt,
                                style = Stroke(width = 4f),
                            )
                        }
                    }
                }
            }
        }
    }
}
