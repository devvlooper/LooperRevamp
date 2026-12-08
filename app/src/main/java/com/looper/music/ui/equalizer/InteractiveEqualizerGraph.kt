package com.looper.music.ui.equalizer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.core.theme.AppRadius
import com.looper.music.platform.TouchHaptics
import kotlin.math.abs

private val BandShortLabels = listOf(
    "65", "92", "131", "185", "262", "370", "523", "740", "1k",
    "1.4k", "2k", "2.9k", "4.1k", "5.9k", "8.3k", "11.7k", "16.6k", "20k",
)

/**
 * Interactive 18-band equalizer graph (-20..+20 dB over 65 Hz..20 kHz log axis).
 * Renders 3 simultaneous curves:
 *  1. Dashed AutoEQ curve
 *  2. Solid User EQ curve with soft vertical gradient fill
 *  3. Thin combined output sum curve
 * Supports tap & vertical drag per band with magnetic zero-snap (|gain| < 0.8 dB -> 0.0) + TouchHaptics.tick().
 */
@Composable
fun InteractiveEqualizerGraph(
    gains: List<Double>,
    enabled: Boolean,
    accentColor: Color,
    autoEqGains: List<Double>? = null,
    onBandChanged: (Int, Double) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val configuration = LocalConfiguration.current
    val graphHeight = if (configuration.screenHeightDp < 680) 200.dp else 290.dp
    var activeDragIndex by remember { mutableStateOf<Int?>(null) }
    var lastSnappedBand by remember { mutableStateOf<Int?>(null) }
    val textMeasurer = rememberTextMeasurer()

    val safeGains = remember(gains) {
        List(18) { i -> gains.getOrElse(i) { 0.0 }.coerceIn(-20.0, 20.0) }
    }

    fun updateFromOffset(offset: Offset, width: Float, height: Float, bandIndex: Int? = null) {
        if (!enabled || width <= 0f || height <= 0f) return
        val colWidth = width / 18f
        val idx = (bandIndex ?: (offset.x / colWidth).toInt()).coerceIn(0, 17)
        val trackTop = with(density) { 16.dp.toPx() }
        val trackBottom = height - with(density) { 24.dp.toPx() }
        val trackHeight = (trackBottom - trackTop).coerceAtLeast(1f)
        val localY = offset.y.coerceIn(trackTop, trackBottom)
        val percent = (trackBottom - localY) / trackHeight
        var gain = (percent * 40.0) - 20.0
        if (abs(gain) < 0.8) {
            gain = 0.0
            if (lastSnappedBand != idx) {
                TouchHaptics.tick(context)
                lastSnappedBand = idx
            }
        } else if (lastSnappedBand == idx) {
            lastSnappedBand = null
        }
        onBandChanged(idx, gain)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(graphHeight)
            .clip(RoundedCornerShape(AppRadius.xxxl))
            .background(Color.White.copy(alpha = 0.02f))
            .border(1.dp, Color.White.copy(alpha = 0.04f), RoundedCornerShape(AppRadius.xxxl))
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures { offset ->
                    TouchHaptics.selection(context)
                    updateFromOffset(offset, size.width.toFloat(), size.height.toFloat())
                }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectDragGestures(
                    onDragStart = { offset ->
                        TouchHaptics.selection(context)
                        val idx = (offset.x / (size.width / 18f)).toInt().coerceIn(0, 17)
                        activeDragIndex = idx
                        updateFromOffset(offset, size.width.toFloat(), size.height.toFloat(), idx)
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        val idx = activeDragIndex ?: return@detectDragGestures
                        updateFromOffset(change.position, size.width.toFloat(), size.height.toFloat(), idx)
                    },
                    onDragEnd = {
                        activeDragIndex = null
                        lastSnappedBand = null
                    },
                    onDragCancel = {
                        activeDragIndex = null
                        lastSnappedBand = null
                    },
                )
            },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val geo = EqualizerCurveGeometry(
                width = w,
                height = h,
                bandCount = 18,
                trackTop = 16.dp.toPx(),
                bottomPadding = 24.dp.toPx(),
            )

            // Horizontal 0 dB, +10 dB, -10 dB grid lines
            listOf(10.0, 0.0, -10.0).forEach { db ->
                val y = geo.mapY(db)
                drawLine(
                    color = Color.White.copy(alpha = if (db == 0.0) 0.14f else 0.05f),
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = if (db == 0.0) 1.2.dp.toPx() else 0.8.dp.toPx(),
                )
            }

            // 1. Dashed AutoEQ curve
            if (autoEqGains != null && autoEqGains.size >= 18) {
                val autoPath = geo.buildCubicPath(autoEqGains.take(18))
                drawPath(
                    path = autoPath,
                    color = accentColor.copy(alpha = if (enabled) 0.38f else 0.18f),
                    style = Stroke(
                        width = 2.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f),
                    ),
                )
            }

            // 2. Solid User EQ curve + gradient fill
            val userPath = geo.buildCubicPath(safeGains)
            val fillPath = Path().apply {
                addPath(userPath)
                lineTo(geo.mapX(17), geo.trackBottom)
                lineTo(geo.mapX(0), geo.trackBottom)
                close()
            }
            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        accentColor.copy(alpha = if (enabled) 0.16f else 0.06f),
                        Color.Transparent,
                    ),
                    startY = geo.trackTop,
                    endY = geo.trackBottom,
                ),
            )
            drawPath(
                path = userPath,
                color = accentColor.copy(alpha = if (enabled) 0.55f else 0.25f),
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round),
            )

            // 3. Thin combined output sum curve
            if (autoEqGains != null && autoEqGains.size >= 18) {
                val sumGains = List(18) { i ->
                    (safeGains[i] + autoEqGains[i]).coerceIn(-20.0, 20.0)
                }
                val sumPath = geo.buildCubicPath(sumGains)
                drawPath(
                    path = sumPath,
                    color = accentColor.copy(alpha = if (enabled) 0.92f else 0.4f),
                    style = Stroke(width = 1.5.dp.toPx()),
                )
            }

            // Control points & frequency labels
            for (i in 0 until 18) {
                val cx = geo.mapX(i)
                val cy = geo.mapY(safeGains[i])
                val isDragging = activeDragIndex == i
                val radius = if (isDragging) 6.dp.toPx() else 3.5.dp.toPx()

                if (isDragging) {
                    drawCircle(
                        color = accentColor.copy(alpha = 0.25f),
                        radius = 12.dp.toPx(),
                        center = Offset(cx, cy),
                    )
                }
                drawCircle(
                    color = if (enabled) Color.White else Color.White.copy(alpha = 0.35f),
                    radius = radius,
                    center = Offset(cx, cy),
                )

                // Draw every 2nd or 3rd label to avoid crowding
                if (i % 3 == 0 || i == 17) {
                    val measured = textMeasurer.measure(
                        text = BandShortLabels[i],
                        style = TextStyle(
                            color = Color.White.copy(alpha = 0.35f),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                    )
                    drawText(
                        textLayoutResult = measured,
                        topLeft = Offset(
                            x = (cx - measured.size.width / 2f).coerceIn(2f, w - measured.size.width - 2f),
                            y = h - measured.size.height - 4.dp.toPx(),
                        ),
                    )
                }
            }
        }
    }
}
