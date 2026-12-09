package com.looper.music.ui.lyrics

import android.content.res.Configuration
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.core.defaults.LyricsStyle
import com.looper.music.core.motion.SubtleZoomSwap
import com.looper.music.core.theme.AppColors
import com.looper.music.core.theme.AppCurves
import com.looper.music.core.theme.AppDurations
import com.looper.music.core.theme.AppFonts
import com.looper.music.core.theme.AppRadius
import com.looper.music.core.theme.AppSpacing
import com.looper.music.playback.LyricLine
import com.looper.music.playback.PlaybackUiState
import com.looper.music.ui.components.ArtworkBox
import com.looper.music.ui.components.formatDuration
import com.looper.music.ui.shaders.AmbientFluidBackground

/**
 * Renders all 12 LyricsScreen styles (`classic`, `arc`, `spatial`, `vinyl`,
 * `editorial`, `karaoke`, `poster`, `oled`, `m3`, `timeline`, `zen`, `bigtype`)
 * with real word-level karaoke highlighting, duet alignment, and tap-to-seek.
 */
@Composable
fun StyledLyricsScreen(
    style: LyricsStyle,
    state: PlaybackUiState,
    tertiaryColor: Color,
    onDismiss: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Long) -> Unit,
) {
    val song = state.currentSong ?: return
    val accent = MaterialTheme.colorScheme.primary
    val context = LocalContext.current
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val listState = rememberLazyListState()

    val playfair = AppFonts.loadFontFamily(context.assets, "Playfair Display")
    val jetbrains = AppFonts.loadFontFamily(context.assets, "JetBrains Mono")
    val spaceGrotesk = AppFonts.loadFontFamily(context.assets, "Space Grotesk")

    LaunchedEffect(state.activeLyricIndex) {
        if (state.activeLyricIndex >= 0) {
            listState.animateScrollToItem((state.activeLyricIndex - 1).coerceAtLeast(0))
        }
    }

    val duration = state.durationMs.coerceAtLeast(1L)
    val progress = (state.positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)

    Box(modifier = Modifier.fillMaxSize()) {
        when (style) {
            LyricsStyle.Oled -> Box(Modifier.fillMaxSize().background(Color.Black))
            LyricsStyle.Editorial -> Box(Modifier.fillMaxSize().background(AppColors.Warm0F))
            LyricsStyle.Timeline -> TimelineGridBackground(modifier = Modifier.fillMaxSize())
            LyricsStyle.Vinyl -> Box(
                Modifier.fillMaxSize().background(
                    Brush.radialGradient(listOf(Color(0xFF241A14), Color(0xFF0D0A08), AppColors.Black05))
                )
            )
            LyricsStyle.Karaoke -> KaraokeSpotlightBackground(accentColor = accent, modifier = Modifier.fillMaxSize())
            LyricsStyle.M3 -> Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        listOf(
                            androidx.compose.ui.graphics.lerp(AppColors.Grey0D, accent, 0.10f),
                            AppColors.Grey0A,
                        )
                    )
                )
            )
            LyricsStyle.Zen -> ZenBreathingBackground(accentColor = accent, modifier = Modifier.fillMaxSize())
            LyricsStyle.BigType -> Box(
                Modifier.fillMaxSize().background(
                    androidx.compose.ui.graphics.lerp(AppColors.Grey08, accent, 0.10f)
                )
            )
            else -> AmbientFluidBackground(
                primaryColor = accent,
                secondaryColor = tertiaryColor,
                animate = state.isPlaying,
                darkness = 0.35f,
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
            // Style-specific Header
            when (style) {
                LyricsStyle.Poster -> Box(modifier = Modifier.fillMaxWidth().height(263.5.dp)) {
                    ArtworkBox(song.artPath, song.title, 263.5.dp, cornerRadius = 0.dp, modifier = Modifier.fillMaxWidth())
                    Box(
                        modifier = Modifier.fillMaxSize().background(
                            Brush.verticalGradient(listOf(Color.Black.copy(0.3f), Color.Black.copy(0.95f)))
                        )
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.align(Alignment.TopStart).padding(8.dp)) {
                        Icon(Icons.Rounded.KeyboardArrowDown, null, tint = Color.White)
                    }
                    Column(modifier = Modifier.align(Alignment.BottomStart).padding(AppSpacing.s20)) {
                        Text("NOW SINGING", style = MaterialTheme.typography.labelSmall, color = accent)
                        Text(song.title, style = MaterialTheme.typography.headlineMedium, color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
                LyricsStyle.Spatial -> Box(modifier = Modifier.fillMaxWidth().padding(AppSpacing.s16), contentAlignment = Alignment.Center) {
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.08f),
                        modifier = Modifier.clickable(onClick = onDismiss),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ArtworkBox(song.artPath, song.title, 32.dp, cornerRadius = AppRadius.pill)
                            Spacer(Modifier.width(10.dp))
                            Text("${song.title} · ${song.artist.orEmpty()}", color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                LyricsStyle.Vinyl -> VinylHeader(song.artPath, song.title, song.artist.orEmpty(), state.isPlaying, playfair, onDismiss)
                else -> Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.s16, vertical = AppSpacing.s10),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Close", tint = Color.White)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = song.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontFamily = if (style == LyricsStyle.Editorial) playfair else spaceGrotesk,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = song.artist ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            color = AppColors.White50,
                            maxLines = 1,
                        )
                    }
                    if (style == LyricsStyle.BigType && state.lyrics.isNotEmpty()) {
                        val idx = (state.activeLyricIndex + 1).coerceAtLeast(1)
                        Text(
                            text = "%02d/%02d".format(idx, state.lyrics.size),
                            fontFamily = jetbrains,
                            color = accent,
                            fontSize = 18.sp,
                        )
                    }
                }
            }

            // Stage / Lyrics Body
            if (state.lyrics.isEmpty()) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text("No synced lyrics available", color = AppColors.White50, style = MaterialTheme.typography.bodyLarge)
                }
            } else if (style == LyricsStyle.BigType) {
                SubtleZoomSwap(
                    targetState = state.activeLyricIndex.coerceAtLeast(0),
                    durationMs = AppDurations.Short4,
                    enterScale = 0.95f,
                    exitScale = 1.02f,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    label = "bigTypeLyricSwap",
                ) { activeIdx ->
                    val cur = state.lyrics.getOrNull(activeIdx)
                    val next = state.lyrics.getOrNull(activeIdx + 1)
                    Column(
                        modifier = Modifier.fillMaxSize().padding(horizontal = AppSpacing.s24),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        if (cur != null) {
                            val bigSize = style.baseFontSizeSp(isLandscape)
                            WordHighlightedText(
                                line = cur,
                                positionMs = state.positionMs,
                                activeColor = accent,
                                upcomingColor = Color.White,
                                fontSize = bigSize.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = spaceGrotesk,
                                lineHeight = (bigSize * style.lineHeightMultiplier()).sp,
                                letterSpacing = (-0.04f * bigSize).sp,
                            )
                        }
                        if (next != null) {
                            HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp), color = Color.White.copy(alpha = 0.14f))
                            Text(next.text, fontSize = 16.sp, color = Color.White.copy(alpha = 0.42f))
                        }
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = AppSpacing.s20),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    itemsIndexed(state.lyrics) { idx, line ->
                        val isActive = idx == state.activeLyricIndex
                        val distance = kotlin.math.abs(idx - state.activeLyricIndex)
                        if (style == LyricsStyle.Zen && distance > 1) return@itemsIndexed

                        val activeSize = style.baseFontSizeSp(isLandscape)
                        val lineWeight = style.baseFontWeight()
                        val lineHeightMult = style.lineHeightMultiplier()
                        val targetLineColor = when (style) {
                            LyricsStyle.Oled -> if (isActive) Color.White else Color.White.copy(alpha = 0.18f)
                            LyricsStyle.Vinyl -> if (isActive) AppColors.Sand else AppColors.Sand.copy(alpha = 0.35f)
                            else -> if (isActive) accent else Color.White.copy(alpha = 0.32f)
                        }
                        val lineColor by animateColorAsState(
                            targetValue = targetLineColor,
                            animationSpec = tween(240, easing = AppCurves.emphasized),
                            label = "lyricLineColor",
                        )
                        val lineScale by animateFloatAsState(
                            targetValue = if (isActive) 1.0f else 0.88f,
                            animationSpec = tween(260, easing = AppCurves.emphasized),
                            label = "lyricLineScale",
                        )
                        val fontFamily = when (style) {
                            LyricsStyle.Vinyl, LyricsStyle.Editorial -> playfair
                            else -> spaceGrotesk
                        }
                        val modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                scaleX = lineScale
                                scaleY = lineScale
                                transformOrigin = when {
                                    style == LyricsStyle.Karaoke || style == LyricsStyle.Zen -> TransformOrigin(0.5f, 0.5f)
                                    line.isOppositeSide -> TransformOrigin(1f, 0.5f)
                                    else -> TransformOrigin(0f, 0.5f)
                                }
                            }
                            .clickable { onSeek(line.startMs) }
                            .let { m ->
                                if (style == LyricsStyle.Spatial && !isActive) m.blur(1.6.dp) else m
                            }
                            .let { m ->
                                if (style == LyricsStyle.Editorial && isActive) {
                                    m.border(2.dp, accent, RoundedCornerShape(4.dp)).padding(start = 12.dp, top = 4.dp, bottom = 4.dp)
                                } else m
                            }
                            .let { m ->
                                if (style == LyricsStyle.M3 && isActive) {
                                    m.clip(RoundedCornerShape(AppRadius.xxxl))
                                        .background(accent.copy(alpha = 0.16f))
                                        .padding(horizontal = 16.dp, vertical = 12.dp)
                                } else m
                            }

                        Row(
                            modifier = modifier,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (style == LyricsStyle.Timeline) {
                                Text(
                                    text = formatDuration(line.startMs),
                                    fontFamily = jetbrains,
                                    fontSize = 11.sp,
                                    color = if (isActive) accent else AppColors.White50,
                                    modifier = Modifier.width(46.dp),
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                if (isActive && line.hasWordTiming) {
                                    WordHighlightedText(
                                        line = line,
                                        positionMs = state.positionMs,
                                        activeColor = lineColor,
                                        upcomingColor = Color.White.copy(alpha = 0.45f),
                                        fontSize = activeSize.sp,
                                        fontWeight = lineWeight,
                                        fontFamily = fontFamily,
                                        lineHeight = (activeSize * lineHeightMult).sp,
                                        alignCenter = style == LyricsStyle.Karaoke || style == LyricsStyle.Zen,
                                    )
                                } else {
                                    Text(
                                        text = line.text,
                                        fontFamily = fontFamily,
                                        fontSize = activeSize.sp,
                                        lineHeight = (activeSize * lineHeightMult).sp,
                                        fontWeight = if (isActive) lineWeight else FontWeight.Medium,
                                        color = lineColor,
                                        textAlign = when {
                                            style == LyricsStyle.Karaoke || style == LyricsStyle.Zen -> TextAlign.Center
                                            line.isOppositeSide -> TextAlign.End
                                            else -> TextAlign.Start
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                                if (line.backgroundText.isNotEmpty()) {
                                    Text(
                                        text = "(${line.backgroundText})",
                                        fontSize = 13.sp,
                                        color = AppColors.White50,
                                        modifier = Modifier.alpha(if (isActive) 0.9f else 0.4f),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Bottom Controls
            val footerBg = if (style == LyricsStyle.BigType) accent else Color.Black.copy(alpha = 0.45f)
            val footerFg = if (style == LyricsStyle.BigType) Color.Black else Color.White
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(footerBg)
                    .padding(horizontal = AppSpacing.s20, vertical = AppSpacing.s14),
            ) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth().height(3.dp),
                    color = if (style == LyricsStyle.BigType) Color.Black else accent,
                    trackColor = footerFg.copy(alpha = 0.2f),
                )
                Spacer(Modifier.height(AppSpacing.s8))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(formatDuration(state.positionMs), fontSize = 12.sp, color = footerFg)
                    if (style == LyricsStyle.Editorial) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            TextButton(onClick = onPrevious) { Text("PREV", color = footerFg) }
                            TextButton(onClick = onPlayPause) { Text(if (state.isPlaying) "PAUSE" else "PLAY", color = footerFg) }
                            TextButton(onClick = onNext) { Text("NEXT", color = footerFg) }
                        }
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = onPrevious) { Icon(Icons.Rounded.SkipPrevious, null, tint = footerFg) }
                            IconButton(onClick = onPlayPause) {
                                Icon(if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, tint = footerFg)
                            }
                            IconButton(onClick = onNext) { Icon(Icons.Rounded.SkipNext, null, tint = footerFg) }
                        }
                    }
                    Text(formatDuration(state.durationMs), fontSize = 12.sp, color = footerFg)
                }
            }
        }
    }
}

@Composable
fun WordHighlightedText(
    line: LyricLine,
    positionMs: Long,
    activeColor: Color,
    upcomingColor: Color,
    fontSize: androidx.compose.ui.unit.TextUnit,
    fontWeight: FontWeight,
    fontFamily: androidx.compose.ui.text.font.FontFamily,
    lineHeight: androidx.compose.ui.unit.TextUnit = androidx.compose.ui.unit.TextUnit.Unspecified,
    letterSpacing: androidx.compose.ui.unit.TextUnit = androidx.compose.ui.unit.TextUnit.Unspecified,
    alignCenter: Boolean = false,
) {
    val annotated = buildAnnotatedString {
        for (word in line.words) {
            val lit = positionMs >= word.startMs
            withStyle(SpanStyle(color = if (lit) activeColor else upcomingColor)) {
                append(word.text)
            }
        }
    }
    Text(
        text = annotated,
        fontFamily = fontFamily,
        fontSize = fontSize,
        fontWeight = fontWeight,
        lineHeight = lineHeight,
        letterSpacing = letterSpacing,
        textAlign = if (alignCenter) TextAlign.Center else TextAlign.Start,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun VinylHeader(
    artPath: String?,
    title: String,
    artist: String,
    isPlaying: Boolean,
    fontFamily: androidx.compose.ui.text.font.FontFamily,
    onDismiss: () -> Unit,
) {
    val transition = rememberInfiniteTransition(label = "vinyl")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = if (isPlaying) 360f else 0f,
        animationSpec = infiniteRepeatable(tween(9_000, easing = LinearEasing), RepeatMode.Restart),
        label = "angle",
    )
    Row(
        modifier = Modifier.fillMaxWidth().padding(AppSpacing.s16),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onDismiss) {
            Icon(Icons.Rounded.KeyboardArrowDown, null, tint = AppColors.Sand)
        }
        Box(modifier = Modifier.size(48.dp).graphicsLayer { rotationZ = angle }) {
            ArtworkBox(artPath, title, 48.dp, cornerRadius = AppRadius.pill)
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontFamily = fontFamily, color = AppColors.Sand, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(artist, color = AppColors.Sand.copy(alpha = 0.65f), fontSize = 12.sp, maxLines = 1)
        }
    }
}
