package com.looper.music.ui.player

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

val ArchArtShape: Shape = GenericShape { size, _ ->
    val r = size.width / 2f
    moveTo(0f, 16f)
    quadraticTo(0f, 0f, 16f, 0f)
    lineTo(size.width - 16f, 0f)
    quadraticTo(size.width, 0f, size.width, 16f)
    lineTo(size.width, size.height - r)
    arcTo(
        rect = androidx.compose.ui.geometry.Rect(0f, size.height - 2 * r, size.width, size.height),
        startAngleDegrees = 0f,
        sweepAngleDegrees = 180f,
        forceMoveTo = false,
    )
    close()
}

val ScallopEdgeShape: Shape = GenericShape { size, _ ->
    val count = 7
    val step = size.width / count
    val depth = 22f
    moveTo(0f, 0f)
    lineTo(size.width, 0f)
    lineTo(size.width, size.height - depth)
    for (i in count downTo 1) {
        val xEnd = (i - 1) * step
        val xMid = xEnd + step / 2f
        quadraticTo(xMid, size.height + depth * 0.6f, xEnd, size.height - depth)
    }
    close()
}

fun expressivePolygonShape(points: Int, innerRatio: Float = 0.82f): Shape = GenericShape { size, _ ->
    val cx = size.width / 2f
    val cy = size.height / 2f
    val rx = size.width / 2f
    val ry = size.height / 2f
    val steps = points * 2
    for (i in 0 until steps) {
        val angle = (i * PI / points) - PI / 2.0
        val factor = if (i % 2 == 0) 1f else innerRatio
        val x = cx + (rx * factor * cos(angle)).toFloat()
        val y = cy + (ry * factor * sin(angle)).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

val CloverArtShape: Shape = expressivePolygonShape(4, innerRatio = 0.72f)
val BurstArtShape: Shape = expressivePolygonShape(12, innerRatio = 0.86f)

@Composable
fun CounterSpinningCloverArt(
    isPlaying: Boolean,
    size: Dp,
    content: @Composable () -> Unit,
) {
    val transition = rememberInfiniteTransition(label = "clover_spin")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = if (isPlaying) 360f else 0f,
        animationSpec = infiniteRepeatable(tween(24_000, easing = LinearEasing), RepeatMode.Restart),
        label = "angle",
    )
    Box(
        modifier = Modifier
            .size(size)
            .graphicsLayer { rotationZ = angle }
            .clip(CloverArtShape),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { rotationZ = -angle },
        ) {
            content()
        }
    }
}

@Composable
fun SpinningBurstPlayButton(
    isPlaying: Boolean,
    accent: Color,
    onAccent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "burst_spin")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = if (isPlaying) 360f else 0f,
        animationSpec = infiniteRepeatable(tween(18_000, easing = LinearEasing), RepeatMode.Restart),
        label = "angle",
    )
    Box(
        modifier = modifier
            .size(96.dp)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { rotationZ = angle }
                .clip(if (isPlaying) BurstArtShape else androidx.compose.foundation.shape.CircleShape)
                .background(accent),
        )
        Icon(
            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            contentDescription = "Play/Pause",
            tint = onAccent,
            modifier = Modifier.size(40.dp),
        )
    }
}

@Composable
fun M3WavySeekBar(
    progress: Float,
    isPlaying: Boolean,
    activeColor: Color,
    inactiveColor: Color,
    onSeekFraction: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "wavy_phase")
    val wavePhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = if (isPlaying) (2f * PI).toFloat() else 0f,
        animationSpec = infiniteRepeatable(tween(1_800, easing = LinearEasing), RepeatMode.Restart),
        label = "wave",
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(34.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    onSeekFraction((offset.x / size.width.toFloat()).coerceIn(0f, 1f))
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    onSeekFraction((change.position.x / size.width.toFloat()).coerceIn(0f, 1f))
                }
            },
    ) {
        val cy = size.height / 2f
        val clamped = progress.coerceIn(0f, 1f)
        val splitX = size.width * clamped

        drawLine(
            color = inactiveColor,
            start = Offset(splitX, cy),
            end = Offset(size.width, cy),
            strokeWidth = 6f,
            cap = StrokeCap.Round,
        )

        if (splitX > 2f) {
            val path = Path().apply {
                val amp = if (isPlaying) 6.5f else 0f
                val step = 6f
                var x = 0f
                moveTo(0f, cy + amp * sin(wavePhase))
                while (x <= splitX) {
                    val y = cy + amp * sin((x / 24f) + wavePhase)
                    lineTo(x, y)
                    x += step
                }
            }
            drawPath(
                path = path,
                color = activeColor,
                style = Stroke(width = 7f, cap = StrokeCap.Round),
            )
        }

        drawLine(
            color = activeColor,
            start = Offset(splitX, cy - 13f),
            end = Offset(splitX, cy + 13f),
            strokeWidth = 6f,
            cap = StrokeCap.Round,
        )
    }
}

@Composable
fun ArcProgressSeekBar(
    progress: Float,
    activeColor: Color,
    inactiveColor: Color,
    onSeekFraction: (Float) -> Unit,
    modifier: Modifier = Modifier,
    centerOffsetDp: Offset? = null,
    rxDp: Float = 0f,
    ryDp: Float = 0f,
    startDeg: Float = 140f,
    endDeg: Float = 40f,
    strokeWidthDp: Float = 6.5f,
) {
    fun fractionAt(pos: Offset, width: Float, height: Float, density: Float): Float {
        if (centerOffsetDp != null && rxDp > 0f && ryDp > 0f) {
            val cx = centerOffsetDp.x * density
            val cy = centerOffsetDp.y * density
            val rx = rxDp * density
            val ry = ryDp * density
            val angleDeg = atan2(((pos.y - cy) / ry).toDouble(), ((pos.x - cx) / rx).toDouble()) * 180.0 / PI
            return ((startDeg - angleDeg.toFloat()) / (startDeg - endDeg)).coerceIn(0f, 1f)
        }
        return (pos.x / width.coerceAtLeast(1f)).coerceIn(0f, 1f)
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .pointerInput(centerOffsetDp, rxDp, ryDp, startDeg, endDeg) {
                detectTapGestures { offset ->
                    onSeekFraction(fractionAt(offset, size.width.toFloat(), size.height.toFloat(), density))
                }
            }
            .pointerInput(centerOffsetDp, rxDp, ryDp, startDeg, endDeg) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    onSeekFraction(fractionAt(change.position, size.width.toFloat(), size.height.toFloat(), density))
                }
            },
    ) {
        val clamped = progress.coerceIn(0f, 1f)
        val strokePx = strokeWidthDp.dp.toPx()

        val arcTopLeft: Offset
        val arcRectSize: Size
        val sDeg: Float
        val sweep: Float

        if (centerOffsetDp != null && rxDp > 0f && ryDp > 0f) {
            val cx = centerOffsetDp.x.dp.toPx()
            val cy = centerOffsetDp.y.dp.toPx()
            val rx = rxDp.dp.toPx()
            val ry = ryDp.dp.toPx()
            arcTopLeft = Offset(cx - rx, cy - ry)
            arcRectSize = Size(rx * 2f, ry * 2f)
            sDeg = startDeg
            sweep = endDeg - startDeg // negative sweep (e.g. 45.4 - 130.7 = -85.3)
        } else {
            arcRectSize = Size(size.width * 1.15f, size.height * 2.4f)
            arcTopLeft = Offset((size.width - arcRectSize.width) / 2f, -arcRectSize.height * 0.56f)
            sDeg = 140f
            sweep = -100f
        }

        drawArc(
            color = inactiveColor,
            startAngle = sDeg,
            sweepAngle = sweep,
            useCenter = false,
            topLeft = arcTopLeft,
            size = arcRectSize,
            style = Stroke(width = strokePx, cap = StrokeCap.Round),
        )
        drawArc(
            color = activeColor,
            startAngle = sDeg,
            sweepAngle = sweep * clamped,
            useCenter = false,
            topLeft = arcTopLeft,
            size = arcRectSize,
            style = Stroke(width = strokePx, cap = StrokeCap.Round),
        )
        val angleRad = Math.toRadians((sDeg + sweep * clamped).toDouble())
        val cx = arcTopLeft.x + arcRectSize.width / 2f
        val cy = arcTopLeft.y + arcRectSize.height / 2f
        val tx = cx + (arcRectSize.width / 2f) * cos(angleRad).toFloat()
        val ty = cy + (arcRectSize.height / 2f) * sin(angleRad).toFloat()
        if (abs(tx) < size.width * 2f) {
            drawCircle(color = activeColor, radius = strokePx * 0.9f, center = Offset(tx, ty))
        }
    }
}

/**
 * 1:1 port of `ExpressiveArtShape` (`expressive_player_widgets.dart`).
 */
enum class ExpressiveArtShape {
    Wavy,
    Scallop,
    Clover,
    Burst,
}

/**
 * 1:1 port of `M3StylePalette` (`expressive_player_widgets.dart`).
 */
data class M3StylePalette(
    val accent: Color,
    val glow: Color,
    val surface: Color,
    val onAccent: Color,
) {
    companion object {
        fun fromAccent(accent: Color, useAccent: Boolean = true): M3StylePalette {
            val resolvedAccent = if (useAccent) accent else Color.White
            return M3StylePalette(
                accent = resolvedAccent,
                glow = resolvedAccent.copy(alpha = 0.32f),
                surface = Color(0xFF0C0C10),
                onAccent = Color.Black,
            )
        }
    }
}

/**
 * 1:1 port of `ExpressiveShapeClipper` (`expressive_player_widgets.dart`).
 */
object ExpressiveShapeClipper {
    fun shapeFor(artShape: ExpressiveArtShape): Shape = when (artShape) {
        ExpressiveArtShape.Wavy -> RoundedCornerShape(28.dp)
        ExpressiveArtShape.Scallop -> expressivePolygonShape(points = 12, innerRatio = 0.88f)
        ExpressiveArtShape.Clover -> expressivePolygonShape(points = 4, innerRatio = 0.72f)
        ExpressiveArtShape.Burst -> expressivePolygonShape(points = 10, innerRatio = 0.78f)
    }
}

/**
 * 1:1 port of `ScallopEdgeClipper` (`expressive_player_widgets.dart`).
 */
object ScallopEdgeClipper {
    fun shape(lobes: Int = 12, innerRatio: Float = 0.88f): Shape =
        expressivePolygonShape(points = lobes, innerRatio = innerRatio)
}

/**
 * 1:1 port of `PlayerControlIcon` (`expressive_player_widgets.dart`).
 */
@Composable
fun PlayerControlIcon(
    assetPath: String,
    contentDescription: String?,
    tint: Color,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    com.looper.music.core.theme.LooperAssetIcon(
        assetPath = assetPath,
        contentDescription = contentDescription,
        tint = tint,
        size = size,
        modifier = modifier,
    )
}

/**
 * 1:1 port of `M3WavySeekRow` (`expressive_player_widgets.dart`).
 */
@Composable
fun M3WavySeekRow(
    positionMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    accentColor: Color,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val progress = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
    M3WavySeekBar(
        progress = progress,
        isPlaying = isPlaying,
        activeColor = accentColor,
        inactiveColor = Color.White.copy(alpha = 0.24f),
        onSeekFraction = { frac -> onSeek((frac * durationMs).toLong()) },
        modifier = modifier,
    )
}

/**
 * 1:1 port of `PlayerArtScaleNotifier` (`expressive_player_widgets.dart`).
 */
class PlayerArtScaleNotifier(initialScale: Float = 1f) {
    var scale: Float = initialScale
        private set

    fun update(next: Float) {
        scale = next.coerceIn(0.8f, 1.2f)
    }
}
