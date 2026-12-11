package com.looper.music.ui.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.ui.components.formatDuration
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

/**
 * 1:1 port of `LineThumbShape` (`lib/ui/widgets/player/squiggly_slider/line_thumb_shape.dart`).
 */
object LineThumbShape {
    val shape: Shape = RoundedCornerShape(4.dp)
    const val THUMB_WIDTH_DP = 8f
    const val THUMB_HEIGHT_DP = 32f
}

@Composable
fun SquigglySlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    isPlaying: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier,
    secondaryTrackValue: Float = 0f,
    disableSquiggle: Boolean = false,
    amplitudeDp: Dp = 4.dp,
    wavelengthDp: Dp = 28.dp,
    strokeWidthDp: Dp = 6.dp,
    thumbGapDp: Dp = 6.dp,
    suppressFirst12Percent: Boolean = false,
    onDragStateChanged: (Boolean) -> Unit = {},
) {
    var phase by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }

    LaunchedEffect(isPlaying, disableSquiggle) {
        if (!isPlaying || disableSquiggle) return@LaunchedEffect
        while (isActive) {
            delay(33L) // ~30fps
            phase = (phase + 0.035f) % 1f
        }
    }

    val clamped = value.coerceIn(0f, 1f)

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(36.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val frac = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                    onValueChange(frac)
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = {
                        isDragging = true
                        onDragStateChanged(true)
                    },
                    onDragEnd = {
                        isDragging = false
                        onDragStateChanged(false)
                    },
                    onDragCancel = {
                        isDragging = false
                        onDragStateChanged(false)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val frac = (change.position.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                        onValueChange(frac)
                    },
                )
            },
    ) {
        val w = size.width
        val cy = size.height / 2f
        val strokePx = strokeWidthDp.toPx()
        val gapPx = thumbGapDp.toPx()
        val thumbX = w * clamped

        // Inactive / buffer track
        val inactiveStart = (thumbX + gapPx).coerceAtMost(w)
        if (inactiveStart < w) {
            drawLine(
                color = Color.White.copy(alpha = 0.20f),
                start = Offset(inactiveStart, cy),
                end = Offset(w, cy),
                strokeWidth = strokePx,
                cap = StrokeCap.Round,
            )
            if (secondaryTrackValue > clamped) {
                val bufEnd = w * secondaryTrackValue.coerceIn(0f, 1f)
                if (bufEnd > inactiveStart) {
                    drawLine(
                        color = Color.White.copy(alpha = 0.34f),
                        start = Offset(inactiveStart, cy),
                        end = Offset(bufEnd, cy),
                        strokeWidth = strokePx,
                        cap = StrokeCap.Round,
                    )
                }
            }
        }

        // Active squiggly path
        val activeEnd = (thumbX - gapPx).coerceAtLeast(0f)
        if (activeEnd > 0f) {
            val ampPx = if (disableSquiggle) 0f else amplitudeDp.toPx()
            val waveLenPx = wavelengthDp.toPx().coerceAtLeast(4f)
            val taperLen = 3f * waveLenPx

            val expressiveGate = if (!suppressFirst12Percent) {
                1f
            } else {
                when {
                    clamped < 0.12f -> 0f
                    clamped < 0.18f -> (clamped - 0.12f) / 0.06f
                    else -> 1f
                }
            }

            val path = Path()
            val stepPx = 3f
            var x = 0f
            while (x <= activeEnd) {
                val distStart = x
                val distEnd = activeEnd - x
                val easeFactor = (min(distStart, distEnd) / taperLen).coerceIn(0f, 1f) * expressiveGate
                val y = cy + sin((x / waveLenPx + phase) * (2f * PI.toFloat())) * ampPx * easeFactor
                if (x == 0f) path.moveTo(x, y) else path.lineTo(x, y)
                x += stepPx
            }
            drawPath(
                path = path,
                color = accentColor,
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )
        }

        // LineThumbShape (8 x 32 dp pill)
        val thumbW = 8.dp.toPx()
        val thumbH = 32.dp.toPx()
        drawRoundRect(
            color = accentColor,
            topLeft = Offset((thumbX - thumbW / 2f).coerceIn(0f, w - thumbW), cy - thumbH / 2f),
            size = Size(thumbW, thumbH),
            cornerRadius = CornerRadius(thumbW / 2f),
        )
    }
}

@Composable
fun ExpressiveSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    isPlaying: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    SquigglySlider(
        value = value,
        onValueChange = onValueChange,
        isPlaying = isPlaying,
        accentColor = accentColor,
        suppressFirst12Percent = true,
        modifier = modifier,
    )
}

@Composable
fun M3GappedSeekRow(
    positionMs: Long,
    durationMs: Long,
    onSeek: (Long) -> Unit,
    accentColor: Color,
    barHeight: Dp = 18.dp,
    thumbHeight: Dp = 40.dp,
    showStopDot: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val dur = durationMs.coerceAtLeast(1L)
    val fraction = (positionMs.toFloat() / dur.toFloat()).coerceIn(0f, 1f)

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(thumbHeight)
                .pointerInput(dur) {
                    detectTapGestures { offset ->
                        val frac = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                        onSeek((frac * dur).toLong())
                    }
                }
                .pointerInput(dur) {
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        val frac = (change.position.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                        onSeek((frac * dur).toLong())
                    }
                },
        ) {
            val w = size.width
            val cy = size.height / 2f
            val barH = barHeight.toPx()
            val gap = 6.dp.toPx()
            val thumbW = 6.dp.toPx()
            val thumbH = thumbHeight.toPx()
            val thumbX = (w * fraction).coerceIn(thumbW / 2f, w - thumbW / 2f)

            val activeW = (thumbX - gap - thumbW / 2f).coerceAtLeast(0f)
            if (activeW > 0f) {
                drawRoundRect(
                    color = accentColor,
                    topLeft = Offset(0f, cy - barH / 2f),
                    size = Size(activeW, barH),
                    cornerRadius = CornerRadius(barH / 2f),
                )
            }

            val inactiveX = (thumbX + gap + thumbW / 2f).coerceAtMost(w)
            if (inactiveX < w) {
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.22f),
                    topLeft = Offset(inactiveX, cy - barH / 2f),
                    size = Size(w - inactiveX, barH),
                    cornerRadius = CornerRadius(barH / 2f),
                )
            }

            if (showStopDot) {
                drawCircle(
                    color = Color.White.copy(alpha = 0.55f),
                    radius = 3.dp.toPx(),
                    center = Offset(w - barH / 2f, cy),
                )
            }

            drawRoundRect(
                color = Color.White,
                topLeft = Offset(thumbX - thumbW / 2f, cy - thumbH / 2f),
                size = Size(thumbW, thumbH),
                cornerRadius = CornerRadius(thumbW / 2f),
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(formatDuration(positionMs), color = Color.White.copy(alpha = 0.65f), fontSize = 12.sp)
            Text(formatDuration(durationMs), color = Color.White.copy(alpha = 0.65f), fontSize = 12.sp)
        }
    }
}

/**
 * 1:1 port of `SquigglySliderTrackShape` (`lib/ui/widgets/player/squiggly_slider/squiggly_slider_track_shape.dart`).
 */
object SquigglySliderTrackShape {
    const val DEFAULT_WAVELENGTH_DP = 24f
    const val DEFAULT_AMPLITUDE_DP = 3f
    const val DEFAULT_STROKE_WIDTH_DP = 3f
}
