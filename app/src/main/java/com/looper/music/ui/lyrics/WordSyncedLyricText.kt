package com.looper.music.ui.lyrics

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.playback.lyrics.TimedLyricLine
import com.looper.music.playback.lyrics.TimedSyllable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * 60fps interpolated position ticker using [withFrameNanos], extrapolating up to 400ms
 * between [PlaybackController] position ticks and snapping on seeks > 250ms.
 */
@Composable
fun rememberInterpolatedPositionMs(
    positionMs: Long,
    isPlaying: Boolean,
): Long {
    var displayMs by remember { mutableLongStateOf(positionMs) }
    var anchorPosMs by remember { mutableLongStateOf(positionMs) }
    var anchorNano by remember { mutableLongStateOf(0L) }

    LaunchedEffect(positionMs) {
        if (abs(positionMs - displayMs) > 250L || !isPlaying) {
            displayMs = positionMs
        }
        anchorPosMs = positionMs
        anchorNano = System.nanoTime()
    }

    LaunchedEffect(isPlaying) {
        if (!isPlaying) return@LaunchedEffect
        while (true) {
            withFrameNanos { frameNano ->
                val elapsedMs = ((frameNano - anchorNano) / 1_000_000L).coerceIn(0L, 400L)
                displayMs = anchorPosMs + elapsedMs
            }
        }
    }

    return displayMs
}

fun isRtlText(text: String): Boolean {
    for (ch in text) {
        val dir = Character.getDirectionality(ch)
        if (dir == Character.DIRECTIONALITY_RIGHT_TO_LEFT ||
            dir == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC ||
            dir == Character.DIRECTIONALITY_RIGHT_TO_LEFT_EMBEDDING ||
            dir == Character.DIRECTIONALITY_RIGHT_TO_LEFT_OVERRIDE
        ) {
            return true
        }
    }
    return false
}

/**
 * Renders a [TimedLyricLine] with 60fps word/char-level synchronization:
 * - `char` mode: horizontal [Brush.linearGradient] wipe shader across each syllable
 * - `word` mode: `-2.dp * fontScale` lift, `sin(π * fraction)` swell, and active glow
 * - `line` mode: whole-line active highlight
 * - Background vocals at `0.62x` scale
 * - Automatic RTL sweep reversal
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WordSyncedLyricText(
    line: TimedLyricLine,
    currentPositionMs: Long,
    isActive: Boolean,
    syncStyle: String,
    activeColor: Color,
    inactiveColor: Color,
    fontSize: TextUnit,
    fontWeight: FontWeight,
    fontFamily: FontFamily?,
    fontStyle: FontStyle = FontStyle.Normal,
    fontScale: Float = 1f,
    textAlign: TextAlign = TextAlign.Start,
    modifier: Modifier = Modifier,
) {
    val isRtl = remember(line.text) { isRtlText(line.text) }

    Column(modifier = modifier) {
        if (!line.hasWordTiming || syncStyle == "line" || !isActive) {
            Text(
                text = line.text,
                color = if (isActive) activeColor else inactiveColor,
                fontSize = fontSize,
                fontWeight = fontWeight,
                fontFamily = fontFamily,
                fontStyle = fontStyle,
                textAlign = textAlign,
                lineHeight = fontSize * 1.32f,
            )
        } else {
            FlowRow {
                line.words.forEach { syllable ->
                    SyllableToken(
                        syllable = syllable,
                        currentPositionMs = currentPositionMs,
                        syncStyle = syncStyle,
                        activeColor = activeColor,
                        inactiveColor = inactiveColor,
                        fontSize = fontSize,
                        fontWeight = fontWeight,
                        fontFamily = fontFamily,
                        fontStyle = fontStyle,
                        fontScale = fontScale,
                        isRtl = isRtl,
                    )
                }
            }
        }

        if (line.background.isNotEmpty()) {
            Spacer(modifier = Modifier.height(4.dp))
            val bgFontSize = (fontSize.value * 0.62f).sp
            val bgText = line.backgroundText
            if (bgText.isNotEmpty()) {
                Text(
                    text = if (bgText.startsWith("(")) bgText else "($bgText)",
                    color = (if (isActive) activeColor else inactiveColor).copy(alpha = 0.72f),
                    fontSize = bgFontSize,
                    fontWeight = FontWeight.Normal,
                    fontFamily = fontFamily,
                    fontStyle = FontStyle.Italic,
                    textAlign = textAlign,
                )
            }
        }
    }
}

@Composable
private fun SyllableToken(
    syllable: TimedSyllable,
    currentPositionMs: Long,
    syncStyle: String,
    activeColor: Color,
    inactiveColor: Color,
    fontSize: TextUnit,
    fontWeight: FontWeight,
    fontFamily: FontFamily?,
    fontStyle: FontStyle,
    fontScale: Float,
    isRtl: Boolean,
) {
    val duration = (syllable.endMs - syllable.startMs).coerceAtLeast(1L)
    val rawFraction = ((currentPositionMs - syllable.startMs).toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    val isCurrentlyActive = currentPositionMs in syllable.startMs..syllable.endMs
    val isPassed = currentPositionMs > syllable.endMs

    val density = LocalDensity.current
    val fontSizePx = with(density) { fontSize.toPx() }
    val estimatedWordWidthPx = (syllable.text.length.coerceAtLeast(1) * fontSizePx * 0.56f).coerceAtLeast(fontSizePx)

    if (syncStyle == "char") {
        val p = if (isPassed) 1f else if (currentPositionMs < syllable.startMs) 0f else rawFraction
        val feather = (fontSizePx * 0.5f / estimatedWordWidthPx).coerceIn(0.03f, 0.45f)
        val brush = if (p <= 0f) {
            null
        } else if (p >= 1f) {
            null
        } else {
            val startStop = (p - feather).coerceIn(0f, 1f)
            val endStop = (p + feather).coerceIn(0f, 1f)
            if (isRtl) {
                Brush.linearGradient(
                    colorStops = arrayOf(
                        0f to inactiveColor,
                        (1f - endStop) to inactiveColor,
                        (1f - startStop) to activeColor,
                        1f to activeColor,
                    ),
                    start = Offset.Zero,
                    end = Offset(estimatedWordWidthPx, 0f),
                )
            } else {
                Brush.linearGradient(
                    colorStops = arrayOf(
                        0f to activeColor,
                        startStop to activeColor,
                        endStop to inactiveColor,
                        1f to inactiveColor,
                    ),
                    start = Offset.Zero,
                    end = Offset(estimatedWordWidthPx, 0f),
                )
            }
        }

        val syllableStyle = if (brush != null) {
            TextStyle(
                brush = brush,
                fontSize = fontSize,
                fontWeight = fontWeight,
                fontFamily = fontFamily,
                fontStyle = fontStyle,
                lineHeight = fontSize * 1.32f,
            )
        } else {
            TextStyle(
                color = if (p >= 1f) activeColor else inactiveColor,
                fontSize = fontSize,
                fontWeight = fontWeight,
                fontFamily = fontFamily,
                fontStyle = fontStyle,
                lineHeight = fontSize * 1.32f,
            )
        }
        Text(
            text = syllable.text,
            style = syllableStyle,
        )
    } else {
        // Word mode: -2.dp * fontScale lift, sin(π * fraction) swell, 450ms glow fade
        val glowAlpha by animateFloatAsState(
            targetValue = if (isCurrentlyActive) 0.55f else 0f,
            animationSpec = tween(durationMillis = 450),
            label = "wordGlow",
        )
        val liftPx = if (isCurrentlyActive) with(density) { (-2f * fontScale).dp.toPx() } else 0f
        val swell = if (isCurrentlyActive) 1f + 0.04f * sin(PI * rawFraction).toFloat() else 1f

        Text(
            text = syllable.text,
            style = TextStyle(
                color = if (isCurrentlyActive || isPassed) activeColor else inactiveColor,
                fontSize = fontSize,
                fontWeight = fontWeight,
                fontFamily = fontFamily,
                fontStyle = fontStyle,
                lineHeight = fontSize * 1.32f,
                shadow = if (glowAlpha > 0.01f) {
                    Shadow(
                        color = activeColor.copy(alpha = glowAlpha),
                        blurRadius = fontSizePx * 0.4f,
                    )
                } else {
                    null
                },
            ),
            modifier = Modifier.graphicsLayer {
                translationY = liftPx
                scaleX = swell
                scaleY = swell
            },
        )
    }
}
