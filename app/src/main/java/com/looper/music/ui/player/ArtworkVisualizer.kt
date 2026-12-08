package com.looper.music.ui.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.looper.music.playback.dsp.SpectrumFrame
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

enum class ArtworkVisualizerType {
    NONE,
    AURA,
    RING,
    WAVE,
    BARS,
    BREATHING,
}

enum class VisualizerIntensity(val gain: Float) {
    SUBTLE(0.6f),
    NORMAL(1.0f),
    STRONG(1.5f),
}

enum class VisualizerColorMode {
    ARTWORK,
    THEME,
    WHITE,
}

/**
 * 5-mode real-time audio-reactive visualizer overlay/wrapper driven by [SpectrumFrame].
 */
@Composable
fun ArtworkVisualizer(
    type: ArtworkVisualizerType,
    frame: SpectrumFrame,
    artworkColor: Color,
    themeColor: Color,
    modifier: Modifier = Modifier,
    intensity: VisualizerIntensity = VisualizerIntensity.NORMAL,
    colorMode: VisualizerColorMode = VisualizerColorMode.ARTWORK,
    cornerRadiusDp: Float = 16f,
    content: @Composable () -> Unit,
) {
    val gain = intensity.gain
    val baseColor = when (colorMode) {
        VisualizerColorMode.ARTWORK -> artworkColor
        VisualizerColorMode.THEME -> themeColor
        VisualizerColorMode.WHITE -> Color.White
    }
    val secondaryColor = when (colorMode) {
        VisualizerColorMode.ARTWORK -> themeColor
        VisualizerColorMode.THEME -> artworkColor
        VisualizerColorMode.WHITE -> Color.White.copy(alpha = 0.72f)
    }

    val breathingScale = if (type == ArtworkVisualizerType.BREATHING) {
        1f + gain * (0.028f * frame.beat + 0.008f * frame.bass)
    } else {
        1f
    }

    Box(
        modifier = modifier.graphicsLayer {
            scaleX = breathingScale
            scaleY = breathingScale
        },
    ) {
        if (type == ArtworkVisualizerType.AURA) {
            AuraVisualizerCanvas(
                frame = frame,
                primary = baseColor,
                secondary = secondaryColor,
                gain = gain,
                cornerRadiusDp = cornerRadiusDp,
            )
        }

        content()

        when (type) {
            ArtworkVisualizerType.RING -> RingVisualizerCanvas(frame, baseColor, secondaryColor, gain)
            ArtworkVisualizerType.WAVE -> WaveVisualizerCanvas(frame, baseColor, secondaryColor, gain)
            ArtworkVisualizerType.BARS -> BarsVisualizerCanvas(frame, baseColor, gain)
            else -> Unit
        }
    }
}

@Composable
private fun AuraVisualizerCanvas(
    frame: SpectrumFrame,
    primary: Color,
    secondary: Color,
    gain: Float,
    cornerRadiusDp: Float,
) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val t = frame.time
        val r = cornerRadiusDp.dp.toPx()
        val expand1 = (8.dp.toPx() + 18.dp.toPx() * frame.bass * gain)
        val expand2 = (12.dp.toPx() + 22.dp.toPx() * frame.mid * gain)

        rotate(degrees = sin(t * 0.8f) * 4f) {
            drawRoundRect(
                color = primary.copy(alpha = (0.28f + 0.25f * frame.energy * gain).coerceIn(0f, 0.75f)),
                topLeft = Offset(-expand1 * 0.5f, -expand1 * 0.5f),
                size = Size(size.width + expand1, size.height + expand1),
                cornerRadius = CornerRadius(r + expand1 * 0.35f),
                style = Stroke(width = (6.dp.toPx() + 6.dp.toPx() * frame.beat * gain)),
            )
        }
        rotate(degrees = cos(t * 0.65f) * -5f) {
            drawRoundRect(
                color = secondary.copy(alpha = (0.20f + 0.22f * frame.high * gain).coerceIn(0f, 0.65f)),
                topLeft = Offset(-expand2 * 0.5f, -expand2 * 0.5f),
                size = Size(size.width + expand2, size.height + expand2),
                cornerRadius = CornerRadius(r + expand2 * 0.45f),
                style = Stroke(width = 4.dp.toPx()),
            )
        }
    }
}

@Composable
private fun RingVisualizerCanvas(
    frame: SpectrumFrame,
    primary: Color,
    secondary: Color,
    gain: Float,
) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val count = 72
        val cx = size.width / 2f
        val cy = size.height / 2f
        val baseR = min(size.width, size.height) * 0.46f
        val rotOffset = frame.time * 0.22f

        for (i in 0 until count) {
            val u = i.toFloat() / count
            // Bass at bottom (PI/2), highs at top (-PI/2)
            val angle = (u * 2.0 * PI + PI / 2.0 + rotOffset).toFloat()
            val bandU = kotlin.math.abs(((u * 2f) - 1f)) // 0 at bottom, 1 at top
            val mag = (frame.bandAt(bandU) * gain).coerceIn(0f, 1.5f)
            val len = 3.dp.toPx() + mag * 22.dp.toPx()
            val cosA = cos(angle)
            val sinA = sin(angle)
            val start = Offset(cx + cosA * baseR, cy + sinA * baseR)
            val end = Offset(cx + cosA * (baseR + len), cy + sinA * (baseR + len))
            val col = if (bandU < 0.45f) primary else secondary
            drawLine(
                color = col.copy(alpha = (0.35f + 0.55f * mag).coerceIn(0f, 0.95f)),
                start = start,
                end = end,
                strokeWidth = 2.4.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
    }
}

@Composable
private fun WaveVisualizerCanvas(
    frame: SpectrumFrame,
    primary: Color,
    secondary: Color,
    gain: Float,
) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val midY = size.height * 0.78f
        val points = 32
        val step = size.width / (points - 1)

        fun buildWavePath(scale: Float, phaseShift: Float): Path {
            val path = Path()
            for (i in 0 until points) {
                val u = i.toFloat() / (points - 1)
                val symU = kotlin.math.abs(u - 0.5f) * 2f
                val amp = frame.bandAt(symU) * gain * 36.dp.toPx() * scale
                val y = midY - amp * (0.5f + 0.5f * sin(u * 6.28f + frame.time * 2.5f + phaseShift))
                val x = i * step
                if (i == 0) path.moveTo(x, y) else {
                    val prevX = (i - 1) * step
                    path.quadraticTo((prevX + x) / 2f, y, x, y)
                }
            }
            return path
        }

        val p1 = buildWavePath(1.0f, 0f)
        val p2 = buildWavePath(0.68f, 1.4f)
        drawPath(p1, color = primary.copy(alpha = 0.72f), style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
        drawPath(p2, color = secondary.copy(alpha = 0.55f), style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
        drawPath(p1, color = Color.White.copy(alpha = 0.35f), style = Stroke(width = 1.dp.toPx(), cap = StrokeCap.Round))
    }
}

@Composable
private fun BarsVisualizerCanvas(
    frame: SpectrumFrame,
    primary: Color,
    gain: Float,
) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f)),
                startY = size.height * 0.55f,
                endY = size.height,
            ),
        )
        val barCount = 28
        val totalW = size.width * 0.86f
        val startX = (size.width - totalW) / 2f
        val slotW = totalW / barCount
        val barW = slotW * 0.54f
        val baseY = size.height * 0.92f
        val maxH = size.height * 0.24f

        for (i in 0 until barCount) {
            val symU = kotlin.math.abs((i.toFloat() / (barCount - 1)) - 0.5f) * 2f
            val mag = (frame.bandAt(symU) * gain).coerceIn(0.04f, 1.3f)
            val h = (mag * maxH).coerceAtLeast(4.dp.toPx())
            val x = startX + i * slotW + (slotW - barW) / 2f
            drawRoundRect(
                color = primary.copy(alpha = (0.45f + 0.50f * mag).coerceIn(0f, 0.95f)),
                topLeft = Offset(x, baseY - h),
                size = Size(barW, h),
                cornerRadius = CornerRadius(barW / 2f),
            )
        }
    }
}
