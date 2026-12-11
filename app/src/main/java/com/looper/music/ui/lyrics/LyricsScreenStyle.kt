package com.looper.music.ui.lyrics

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.core.defaults.LyricsStyle
import com.looper.music.core.theme.AppFonts
import com.looper.music.ui.components.ArtworkBox
import com.looper.music.ui.components.formatDuration
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 1:1 port of `LyricsScreenStyle` (`lyrics_screen_style.dart`).
 */
typealias LyricsScreenStyle = LyricsStyle

/**
 * 1:1 port of `LyricsTextSpec` (`lyrics_screen_style.dart`).
 */
data class LyricsTextSpec(
    val family: String = AppFonts.SPACE_GROTESK,
    val weight: FontWeight = FontWeight.Bold,
    val activeSizeSp: Float = 25f,
    val lineHeight: Float = 1.3f,
    val align: TextAlign = TextAlign.Start,
    val activeColorOverride: Color? = null,
    val letterSpacingEm: Float? = null,
)

/**
 * 1:1 port of `ResolvedLyricsTextConfig` (`lyrics_screen_style.dart`).
 */
data class ResolvedLyricsTextConfig(
    val family: String,
    val weight: FontWeight,
    val activeSizeSp: Float,
    val lineHeight: Float,
    val align: TextAlign,
    val activeColor: Color?,
    val letterSpacingEm: Float?,
)

/**
 * 1:1 port of `LyricsLandscapeLayoutNotifier` (`lyrics_screen_style.dart`).
 */
class LyricsLandscapeLayoutNotifier(
    initial: LyricsLandscapeLayout = LyricsLandscapeLayout.LEFT_CONTROLS,
) {
    private val _layout = MutableStateFlow(initial)
    val layout: StateFlow<LyricsLandscapeLayout> = _layout.asStateFlow()

    fun set(next: LyricsLandscapeLayout) {
        _layout.value = next
    }
}

enum class LyricsLandscapeLayout {
    LEFT_CONTROLS,
    RIGHT_CONTROLS,
    LYRICS_ONLY,
}

fun LyricsStyle.landscapeLayout(): LyricsLandscapeLayout = when {
    !isSideLandscape -> LyricsLandscapeLayout.LYRICS_ONLY
    this == LyricsStyle.Arc -> LyricsLandscapeLayout.RIGHT_CONTROLS
    else -> LyricsLandscapeLayout.LEFT_CONTROLS
}

fun LyricsStyle.baseFontSizeSp(isLandscape: Boolean = false): Float = when (this) {
    LyricsStyle.Classic -> 25f
    LyricsStyle.Arc -> 24f
    LyricsStyle.Spatial -> 28f
    LyricsStyle.Vinyl -> 23f
    LyricsStyle.Editorial -> 23f
    LyricsStyle.Karaoke -> 28f
    LyricsStyle.Poster -> 22f
    LyricsStyle.Oled -> 23f
    LyricsStyle.M3 -> 24f
    LyricsStyle.Timeline -> 20f
    LyricsStyle.Zen -> if (isLandscape) 26f else 30f
    LyricsStyle.BigType -> if (isLandscape) 38f else 42f
}

fun LyricsStyle.baseFontWeight(): FontWeight = when (this) {
    LyricsStyle.Vinyl,
    LyricsStyle.Editorial,
    LyricsStyle.Oled,
    LyricsStyle.Timeline -> FontWeight.Medium
    LyricsStyle.BigType -> FontWeight.ExtraBold
    else -> FontWeight.Bold
}

fun LyricsStyle.lineHeightMultiplier(): Float = when (this) {
    LyricsStyle.Vinyl,
    LyricsStyle.Editorial,
    LyricsStyle.Oled,
    LyricsStyle.Timeline -> 1.24f
    LyricsStyle.Zen -> 1.20f
    LyricsStyle.BigType -> 1.02f
    else -> 1.22f
}

fun LyricsStyle.letterSpacingEm(): Float? = when (this) {
    LyricsStyle.BigType -> -0.04f
    else -> null
}

fun LyricsStyle.defaultAlignment(): TextAlign = when (this) {
    LyricsStyle.Karaoke, LyricsStyle.Zen -> TextAlign.Center
    else -> TextAlign.Start
}

fun LyricsStyle.accentFontFamily(
    playfair: FontFamily?,
    jetbrains: FontFamily?,
    spaceGrotesk: FontFamily?,
    userFont: FontFamily?,
): FontFamily? = when (this) {
    LyricsStyle.Vinyl, LyricsStyle.Editorial -> userFont ?: playfair
    else -> userFont ?: spaceGrotesk
}

/**
 * Curved arc seek/transport + radial art accent for [LyricsStyle.Arc].
 */
@Composable
fun LyricsArcControls(
    artworkPath: String?,
    title: String,
    artist: String,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    accentColor: Color,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val safeDuration = durationMs.coerceAtLeast(1L)
    val progress = (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier.size(148.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val strokeWidth = 6.dp.toPx()
                val inset = strokeWidth / 2f
                val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
                drawArc(
                    color = Color.White.copy(alpha = 0.16f),
                    startAngle = 140f,
                    sweepAngle = 260f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                )
                drawArc(
                    color = accentColor,
                    startAngle = 140f,
                    sweepAngle = 260f * progress,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                )
            }
            ArtworkBox(
                artPath = artworkPath,
                contentDescription = title,
                size = 116.dp,
                cornerRadius = 58.dp,
            )
        }

        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = formatDuration(positionMs),
                color = Color.White.copy(alpha = 0.65f),
                fontSize = 11.sp,
            )
            Text(
                text = formatDuration(durationMs),
                color = Color.White.copy(alpha = 0.65f),
                fontSize = 11.sp,
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            IconButton(onClick = onPrevious) {
                Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", tint = Color.White)
            }
            Surface(
                shape = CircleShape,
                color = accentColor,
                contentColor = Color.Black,
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onPlayPause),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        modifier = Modifier.size(28.dp),
                    )
                }
            }
            IconButton(onClick = onNext) {
                Icon(Icons.Rounded.SkipNext, contentDescription = "Next", tint = Color.White)
            }
        }
    }
}
