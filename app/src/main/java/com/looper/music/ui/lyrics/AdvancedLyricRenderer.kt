package com.looper.music.ui.lyrics

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.playback.lyrics.TimedLyricLine
import com.looper.music.playback.lyrics.isInstrumentalText
import kotlin.math.abs

/**
 * Renders a single [TimedLyricLine] with distance-based opacity/blur, duet alignment (`isOppositeSide`),
 * instrumental pulse, translation/romanization sub-lines, multi-line selection highlight, and tap-to-seek.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AdvancedLyricRenderer(
    line: TimedLyricLine,
    index: Int,
    activeIndex: Int,
    currentPositionMs: Long,
    isSynced: Boolean,
    syncStyle: String,
    activeColor: Color,
    inactiveColor: Color,
    inactiveOpacity: Float = 0.35f,
    disableBlur: Boolean = false,
    fontSize: TextUnit = 24.sp,
    fontWeight: FontWeight = FontWeight.Bold,
    fontFamily: FontFamily? = null,
    fontStyle: FontStyle = FontStyle.Normal,
    fontScale: Float = 1f,
    baseAlignment: TextAlign = TextAlign.Start,
    showTranslation: Boolean = false,
    showRomanization: Boolean = false,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    isSearchMatch: Boolean = false,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isActive = isSynced && index == activeIndex
    val distance = if (activeIndex >= 0) abs(index - activeIndex) else 0
    val distanceAlpha = when {
        !isSynced -> 0.92f
        isActive -> 1f
        distance == 1 -> (inactiveOpacity + 0.12f).coerceIn(0.2f, 0.85f)
        else -> inactiveOpacity.coerceIn(0.15f, 0.7f)
    }
    val blurRadius = if (!disableBlur && isSynced && !isActive && distance >= 3) {
        ((distance - 2) * 0.7f).coerceAtMost(2.5f).dp
    } else {
        0.dp
    }

    val effectiveAlign = when {
        line.isOppositeSide && baseAlignment == TextAlign.Start -> TextAlign.End
        line.isOppositeSide && baseAlignment == TextAlign.End -> TextAlign.Start
        else -> baseAlignment
    }
    val boxAlignment = when (effectiveAlign) {
        TextAlign.Center -> Alignment.Center
        TextAlign.End -> Alignment.CenterEnd
        else -> Alignment.CenterStart
    }

    val containerBg = when {
        isSelected -> activeColor.copy(alpha = 0.18f)
        isSearchMatch -> activeColor.copy(alpha = 0.10f)
        else -> Color.Transparent
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(containerBg)
            .combinedClickable(
                onClick = onTap,
                onLongClick = onLongPress,
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        contentAlignment = boxAlignment,
    ) {
        Column(
            modifier = Modifier
                .alpha(if (isSelectionMode && isSelected) 1f else distanceAlpha)
                .then(if (blurRadius > 0.dp) Modifier.blur(blurRadius) else Modifier),
            horizontalAlignment = when (effectiveAlign) {
                TextAlign.Center -> Alignment.CenterHorizontally
                TextAlign.End -> Alignment.End
                else -> Alignment.Start
            },
        ) {
            if (line.isInstrumental || isInstrumentalText(line.text)) {
                PulsingInstrumentalIcon(
                    color = if (isActive) activeColor else inactiveColor,
                    isActive = isActive,
                )
            } else {
                WordSyncedLyricText(
                    line = line,
                    currentPositionMs = currentPositionMs,
                    isActive = isActive,
                    syncStyle = syncStyle,
                    activeColor = activeColor,
                    inactiveColor = inactiveColor,
                    fontSize = fontSize,
                    fontWeight = if (isActive) FontWeight.ExtraBold else fontWeight,
                    fontFamily = fontFamily,
                    fontStyle = fontStyle,
                    fontScale = fontScale,
                    textAlign = effectiveAlign,
                )
            }

            if (showRomanization && !line.romanization.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = line.romanization.orEmpty(),
                    color = (if (isActive) activeColor else inactiveColor).copy(alpha = 0.72f),
                    fontSize = (fontSize.value * 0.65f).sp,
                    fontWeight = FontWeight.Normal,
                    fontFamily = fontFamily,
                    textAlign = effectiveAlign,
                )
            }

            if (showTranslation && !line.translation.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = line.translation.orEmpty(),
                    color = (if (isActive) activeColor else inactiveColor).copy(alpha = 0.78f),
                    fontSize = (fontSize.value * 0.68f).sp,
                    fontWeight = FontWeight.Medium,
                    fontFamily = fontFamily,
                    textAlign = effectiveAlign,
                )
            }
        }
    }
}

/**
 * 1:1 port of `AdvancedLyricLine` (`advanced_lyric_line.dart`).
 */
@Composable
fun AdvancedLyricLine(
    line: TimedLyricLine,
    index: Int,
    activeIndex: Int,
    currentPositionMs: Long,
    isSynced: Boolean,
    syncStyle: String,
    activeColor: Color,
    inactiveColor: Color,
    inactiveOpacity: Float = 0.35f,
    disableBlur: Boolean = false,
    fontSize: TextUnit = 24.sp,
    fontWeight: FontWeight = FontWeight.Bold,
    fontFamily: FontFamily? = null,
    fontStyle: FontStyle = FontStyle.Normal,
    fontScale: Float = 1f,
    baseAlignment: TextAlign = TextAlign.Start,
    showTranslation: Boolean = false,
    showRomanization: Boolean = false,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    isSearchMatch: Boolean = false,
    onTap: () -> Unit,
    onLongPress: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    AdvancedLyricRenderer(
        line = line,
        index = index,
        activeIndex = activeIndex,
        currentPositionMs = currentPositionMs,
        isSynced = isSynced,
        syncStyle = syncStyle,
        activeColor = activeColor,
        inactiveColor = inactiveColor,
        inactiveOpacity = inactiveOpacity,
        disableBlur = disableBlur,
        fontSize = fontSize,
        fontWeight = fontWeight,
        fontFamily = fontFamily,
        fontStyle = fontStyle,
        fontScale = fontScale,
        baseAlignment = baseAlignment,
        showTranslation = showTranslation,
        showRomanization = showRomanization,
        isSelectionMode = isSelectionMode,
        isSelected = isSelected,
        isSearchMatch = isSearchMatch,
        onTap = onTap,
        onLongPress = onLongPress,
        modifier = modifier,
    )
}
