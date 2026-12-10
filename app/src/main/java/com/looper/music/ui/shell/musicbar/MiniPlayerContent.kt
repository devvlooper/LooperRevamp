package com.looper.music.ui.shell.musicbar

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.ColorUtils
import coil3.compose.AsyncImage
import com.looper.music.R
import com.looper.music.core.defaults.AppDefaults
import com.looper.music.core.defaults.MusicBarStyle
import com.looper.music.core.motion.SubtleElementChange
import com.looper.music.core.motion.SubtleZoomSwap
import com.looper.music.core.motion.subtlePressScale
import com.looper.music.core.theme.AppColors
import com.looper.music.core.theme.AppCurves
import com.looper.music.core.theme.AppDurations
import com.looper.music.core.theme.AppFonts
import com.looper.music.core.theme.AppIcons
import com.looper.music.core.theme.AppRadius
import com.looper.music.core.theme.AppSpacing
import com.looper.music.core.theme.LooperAssetIcon
import com.looper.music.core.theme.LooperPlayingGif
import com.looper.music.core.theme.s
import com.looper.music.core.theme.ts
import com.looper.music.core.utils.Motion
import com.looper.music.platform.TouchHaptics
import com.looper.music.ui.shell.supportsPlatformBlur

data class MiniPlayerData(
    val title: String,
    val artist: String,
    val artworkModel: Any?,
    val isPlaying: Boolean,
    val isBuffering: Boolean = false,
    val progress: Float = 0f,
    val primaryColor: Color = Color(0xFF262626),
)

private fun hslDarken(color: Color, targetLightness: Float, saturationScale: Float = 1f): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(color.toArgb(), hsl)
    hsl[1] = (hsl[1] * saturationScale).coerceIn(0f, 1f)
    hsl[2] = targetLightness.coerceIn(0f, 1f)
    return Color(ColorUtils.HSLToColor(hsl))
}

@Composable
private fun MiniGlassBox(
    shape: Shape,
    useBlur: Boolean,
    blurSigma: Float,
    fillColor: Color,
    fallbackColor: Color,
    borderColor: Color? = null,
    borderWidth: Dp = 1.dp,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val activeBlur = useBlur && supportsPlatformBlur() && blurSigma > 0f
    val bg = if (useBlur) fillColor else fallbackColor

    Box(
        modifier = modifier
            .clip(shape)
            .then(
                if (borderColor != null) Modifier.border(borderWidth, borderColor, shape)
                else Modifier,
            ),
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .then(if (activeBlur) Modifier.blur(blurSigma.coerceIn(0f, 32f).dp) else Modifier)
                .background(bg),
        )
        content()
    }
}

@Composable
fun MiniPlayerContent(
    style: MusicBarStyle,
    data: MiniPlayerData,
    compact: Boolean,
    frostedMusicBar: Boolean,
    isFluidMoving: Boolean,
    onTap: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onArtworkPositioned: ((Rect) -> Unit)? = null,
    useBlur: Boolean = frostedMusicBar,
    enableDynamicTheming: Boolean = true,
    cardBlurSigma: Float = if (frostedMusicBar) 3f else AppDefaults.MUSIC_BAR_BLUR_INTENSITY,
    forceTransparentPillSurface: Boolean = false,
    hideArtwork: Boolean = false,
    applyHorizontalMargin: Boolean = true,
    enableInternalSwipe: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    var dragAccum by remember { mutableFloatStateOf(0f) }

    val swipeModifier = if (enableInternalSwipe) {
        Modifier.pointerInput(Unit) {
            detectHorizontalDragGestures(
                onDragStart = { dragAccum = 0f },
                onHorizontalDrag = { _, dragAmount -> dragAccum += dragAmount },
                onDragEnd = {
                    if (dragAccum < -64f) {
                        TouchHaptics.light(view)
                        onNext()
                    } else if (dragAccum > 64f) {
                        TouchHaptics.light(view)
                        onPrevious()
                    }
                    dragAccum = 0f
                },
            )
        }
    } else {
        Modifier
    }

    val horizontalMarginMod = if (applyHorizontalMargin) {
        Modifier.padding(horizontal = FluidPlayerGeometry.miniMargin)
    } else {
        Modifier
    }

    when (style) {
        MusicBarStyle.Pill -> PillMiniPlayer(
            data = data,
            compact = compact,
            frosted = frostedMusicBar,
            useBlur = useBlur && !isFluidMoving,
            enableDynamicTheming = enableDynamicTheming,
            blurSigma = cardBlurSigma,
            forceTransparent = forceTransparentPillSurface,
            hideArtwork = hideArtwork,
            onTap = onTap,
            onPlayPause = onPlayPause,
            onNext = onNext,
            onArtworkPositioned = onArtworkPositioned,
            modifier = modifier.then(horizontalMarginMod).then(swipeModifier),
        )

        MusicBarStyle.Sections -> SectionsMiniPlayer(
            data = data,
            compact = compact,
            frosted = frostedMusicBar,
            useBlur = useBlur && !isFluidMoving,
            blurSigma = cardBlurSigma,
            hideArtwork = hideArtwork,
            onTap = onTap,
            onPlayPause = onPlayPause,
            onNext = onNext,
            onArtworkPositioned = onArtworkPositioned,
            modifier = modifier.then(horizontalMarginMod).then(swipeModifier),
        )

        MusicBarStyle.ArtGlow -> ArtglowMiniPlayer(
            data = data,
            compact = compact,
            hideArtwork = hideArtwork,
            onTap = onTap,
            onPlayPause = onPlayPause,
            onNext = onNext,
            onArtworkPositioned = onArtworkPositioned,
            modifier = modifier.then(horizontalMarginMod).then(swipeModifier),
        )

        MusicBarStyle.Bare -> BareMiniPlayer(
            data = data,
            compact = compact,
            useBlur = useBlur && !isFluidMoving,
            blurSigma = cardBlurSigma,
            hideArtwork = hideArtwork,
            onTap = onTap,
            onPlayPause = onPlayPause,
            onNext = onNext,
            onArtworkPositioned = onArtworkPositioned,
            modifier = modifier.then(horizontalMarginMod).then(swipeModifier),
        )
    }
}

@Composable
private fun MiniArtwork(
    model: Any?,
    size: Dp,
    cornerRadius: Dp,
    isPlaying: Boolean,
    showPlayingBadge: Boolean = false,
    hideArtwork: Boolean = false,
    onPositioned: ((Rect) -> Unit)? = null,
) {
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = Modifier
            .size(size)
            .onGloballyPositioned { coords -> onPositioned?.invoke(coords.boundsInRoot()) }
            .alpha(if (hideArtwork) 0f else 1f)
            .clip(shape)
            .background(Color(0xFF1E1E1E))
            .border(0.2.dp, Color.White.copy(alpha = 0.15f), shape),
        contentAlignment = Alignment.Center,
    ) {
        Crossfade(
            targetState = model,
            animationSpec = tween(220),
            label = "miniArtworkCrossfade",
        ) { art ->
            AsyncImage(
                model = art,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        AnimatedVisibility(
            visible = isPlaying && showPlayingBadge,
            enter = fadeIn(tween(180)) + scaleIn(tween(180), initialScale = 0.7f),
            exit = fadeOut(tween(140)) + scaleOut(tween(140), targetScale = 0.7f),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(3.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center,
            ) {
                LooperPlayingGif(size = 10.dp, tint = Color.White)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MiniTrackInfo(
    title: String,
    artist: String,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    val reducedMotion = Motion.reducedOf()
    val marqueeMod = if (reducedMotion) Modifier else Modifier.basicMarquee(iterations = Int.MAX_VALUE)

    SubtleElementChange(
        targetState = title to artist,
        durationMs = 200,
        modifier = modifier,
        label = "miniTrackInfoSwap",
    ) { (trackTitle, trackArtist) ->
        Column(verticalArrangement = Arrangement.Center) {
            Text(
                text = trackTitle,
                fontFamily = AppFonts.family(AppFonts.JOST),
                fontSize = (if (compact) 15f else 16f).ts,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.2.sp,
                color = Color.White,
                maxLines = 1,
                softWrap = false,
                modifier = marqueeMod,
            )
            Text(
                text = trackArtist,
                fontFamily = AppFonts.family(AppFonts.JOST),
                fontSize = (if (compact) 12f else 13f).ts,
                fontWeight = FontWeight.Normal,
                letterSpacing = 0.2.sp,
                color = Color.White.copy(alpha = 0.65f),
                maxLines = 1,
                softWrap = false,
                modifier = marqueeMod,
            )
        }
    }
}

@Composable
private fun MiniPlayPauseButton(
    isPlaying: Boolean,
    isBuffering: Boolean,
    iconSize: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val primary = MaterialTheme.colorScheme.primary
    val cd = stringResource(if (isPlaying) R.string.pause else R.string.play)

    Box(
        modifier = modifier
            .subtlePressScale(pressedScale = 0.88f)
            .clip(CircleShape)
            .semantics { contentDescription = cd }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClickLabel = cd,
            ) {
                TouchHaptics.light(view)
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(contentAlignment = Alignment.Center) {
            SubtleZoomSwap(
                targetState = isPlaying,
                durationMs = 160,
                enterScale = 0.78f,
                exitScale = 0.78f,
                label = "miniPlayPauseSwap",
            ) { playing ->
                LooperAssetIcon(
                    assetPath = if (playing) AppIcons.pause else AppIcons.play,
                    tint = Color.White,
                    size = iconSize,
                )
            }
            if (isBuffering) {
                CircularProgressIndicator(
                    modifier = Modifier.size(iconSize + 14.dp),
                    strokeWidth = 2.dp,
                    color = primary,
                )
            }
        }
    }
}

@Composable
private fun MiniNextButton(
    iconSize: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val cd = stringResource(R.string.skipNext)

    Box(
        modifier = modifier
            .subtlePressScale(pressedScale = 0.88f)
            .clip(CircleShape)
            .semantics { contentDescription = cd }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClickLabel = cd,
            ) {
                TouchHaptics.light(view)
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        LooperAssetIcon(
            assetPath = AppIcons.miniNext,
            tint = Color.White,
            size = iconSize,
            modifier = Modifier.size(width = iconSize, height = iconSize * (15f / 18f)),
        )
    }
}

/**
 * 01 · Pill (default): `66.dp` (`56.dp` compact), `33.dp` corner radius, circular `47.dp`
 * (`40.dp` compact) art, `1.dp` vertical divider (`white@0.15`), `104.dp` (`96.dp`) control box,
 * frosted `#0DFFFFFF` (`sigma 3`) / dark `#80262626` (`#40262626`), border `white@0.05 (1.2.dp)`.
 */
@Composable
private fun PillMiniPlayer(
    data: MiniPlayerData,
    compact: Boolean,
    frosted: Boolean,
    useBlur: Boolean,
    enableDynamicTheming: Boolean,
    blurSigma: Float,
    forceTransparent: Boolean,
    hideArtwork: Boolean,
    onTap: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onArtworkPositioned: ((Rect) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val h = if (compact) 56.dp else FluidPlayerGeometry.miniHeight
    val artSize = FluidPlayerGeometry.miniArtSize(compact = compact)
    val iconSize = (if (compact) 15f else 17f).s
    val shape = RoundedCornerShape(FluidPlayerGeometry.restRadius(pill = true))
    val surfaceFallback = MaterialTheme.colorScheme.surfaceContainer

    val effectiveFill = when {
        forceTransparent -> Color.Transparent
        frosted -> AppColors.White5
        useBlur && enableDynamicTheming -> Color(0x80262626)
        useBlur -> Color(0x40262626)
        else -> surfaceFallback
    }
    val effectiveSigma = if (frosted) 3f else blurSigma

    val innerRow: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { onTap() },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Spacer(Modifier.width(FluidPlayerGeometry.miniArtLeft))
            MiniArtwork(
                model = data.artworkModel,
                size = artSize,
                cornerRadius = artSize / 2f,
                isPlaying = data.isPlaying,
                hideArtwork = hideArtwork,
                onPositioned = onArtworkPositioned,
            )
            Spacer(Modifier.width(AppSpacing.s12))
            MiniTrackInfo(
                title = data.title,
                artist = data.artist,
                compact = compact,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(AppSpacing.s12))
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .fillMaxHeight()
                    .padding(vertical = AppSpacing.s14)
                    .background(Color.White.copy(alpha = 0.15f)),
            )
            Row(
                modifier = Modifier
                    .width(if (compact) 96.dp else 104.dp)
                    .fillMaxHeight(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MiniPlayPauseButton(
                    isPlaying = data.isPlaying,
                    isBuffering = data.isBuffering,
                    iconSize = iconSize,
                    onClick = onPlayPause,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
                MiniNextButton(
                    iconSize = iconSize,
                    onClick = onNext,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
            }
            Spacer(Modifier.width(AppSpacing.s8))
        }
    }

    if (forceTransparent) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(h)
                .subtlePressScale(pressedScale = 0.985f)
                .clip(shape),
        ) {
            innerRow()
        }
    } else {
        MiniGlassBox(
            shape = shape,
            useBlur = useBlur || frosted,
            blurSigma = effectiveSigma,
            fillColor = effectiveFill,
            fallbackColor = surfaceFallback,
            borderColor = Color.White.copy(alpha = 0.05f),
            borderWidth = 1.2.dp,
            modifier = modifier
                .fillMaxWidth()
                .height(h)
                .subtlePressScale(pressedScale = 0.985f),
        ) {
            innerRow()
        }
    }
}

/**
 * 02 · Sections: 3 separated glass pieces with `6.dp` gaps (`white@0.06` 1dp border):
 * info pill (`TL/BL: 32.dp, TR/BR: 12.dp`), Play piece (`60.dp`, `r: 12.dp`),
 * Next piece (`56.dp`, `TL/BL: 12.dp, TR/BR: 32.dp`).
 */
@Composable
private fun SectionsMiniPlayer(
    data: MiniPlayerData,
    compact: Boolean,
    frosted: Boolean,
    useBlur: Boolean,
    blurSigma: Float,
    hideArtwork: Boolean,
    onTap: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onArtworkPositioned: ((Rect) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val h = if (compact) 56.dp else FluidPlayerGeometry.miniHeight
    val artSize = FluidPlayerGeometry.miniArtSize(compact = compact)
    val pieceFill = if (frosted) AppColors.White5 else Color(0xB3262626)
    val pieceFallback = if (frosted) AppColors.White5 else Color(0xFF1C1C1C)
    val playFill = Color.White.copy(alpha = 0.12f)
    val playFallback = Color(0xFF2B2B2B)
    val borderColor = Color.White.copy(alpha = 0.06f)

    val infoShape = RoundedCornerShape(
        topStart = AppRadius.x5l,
        bottomStart = AppRadius.x5l,
        topEnd = AppRadius.lg,
        bottomEnd = AppRadius.lg,
    )
    val playShape = RoundedCornerShape(AppRadius.lg)
    val nextShape = RoundedCornerShape(
        topStart = AppRadius.lg,
        bottomStart = AppRadius.lg,
        topEnd = AppRadius.x5l,
        bottomEnd = AppRadius.x5l,
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(h),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.s6),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MiniGlassBox(
            shape = infoShape,
            useBlur = useBlur,
            blurSigma = blurSigma,
            fillColor = pieceFill,
            fallbackColor = pieceFallback,
            borderColor = borderColor,
            borderWidth = 1.dp,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .subtlePressScale(pressedScale = 0.985f),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { onTap() },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Spacer(Modifier.width(FluidPlayerGeometry.miniArtLeft))
                MiniArtwork(
                    model = data.artworkModel,
                    size = artSize,
                    cornerRadius = artSize / 2f,
                    isPlaying = data.isPlaying,
                    hideArtwork = hideArtwork,
                    onPositioned = onArtworkPositioned,
                )
                Spacer(Modifier.width(AppSpacing.s12))
                MiniTrackInfo(
                    title = data.title,
                    artist = data.artist,
                    compact = compact,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(AppSpacing.s12))
            }
        }

        MiniGlassBox(
            shape = playShape,
            useBlur = useBlur,
            blurSigma = blurSigma,
            fillColor = playFill,
            fallbackColor = playFallback,
            borderColor = borderColor,
            borderWidth = 1.dp,
            modifier = Modifier
                .width(60.dp)
                .fillMaxHeight(),
        ) {
            MiniPlayPauseButton(
                isPlaying = data.isPlaying,
                isBuffering = data.isBuffering,
                iconSize = 18.s,
                onClick = onPlayPause,
                modifier = Modifier.fillMaxSize(),
            )
        }

        MiniGlassBox(
            shape = nextShape,
            useBlur = useBlur,
            blurSigma = blurSigma,
            fillColor = pieceFill,
            fallbackColor = pieceFallback,
            borderColor = borderColor,
            borderWidth = 1.dp,
            modifier = Modifier
                .width(56.dp)
                .fillMaxHeight(),
        ) {
            MiniNextButton(
                iconSize = 17.s,
                onClick = onNext,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/**
 * 03 · Art Glow: `32.dp` radius, `white@0.07` border, no blur; `LinearGradient`
 * `[c1(L=0.15), c2(L=0.11, S*0.7), Grey18]` stops `[0, 0.70, 1.0]` + `white@0.06` sweep.
 */
@Composable
private fun ArtglowMiniPlayer(
    data: MiniPlayerData,
    compact: Boolean,
    hideArtwork: Boolean,
    onTap: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onArtworkPositioned: ((Rect) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val h = if (compact) 56.dp else FluidPlayerGeometry.miniHeight
    val artSize = FluidPlayerGeometry.miniArtSize(compact = compact)
    val iconSize = (if (compact) 15f else 17f).s
    val isFallbackDefault = data.primaryColor == Color(0xFF262626)

    val targetC1 = if (isFallbackDefault) Color(0xFF2A1640) else hslDarken(data.primaryColor, 0.15f)
    val targetC2 = if (isFallbackDefault) Color(0xFF2A1A1A) else hslDarken(data.primaryColor, 0.11f, 0.7f)

    val c1 by animateColorAsState(targetC1, tween(AppDurations.medium2), label = "artglowC1")
    val c2 by animateColorAsState(targetC2, tween(AppDurations.medium2), label = "artglowC2")
    val shape = RoundedCornerShape(AppRadius.x5l)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(h)
            .subtlePressScale(pressedScale = 0.985f)
            .clip(shape)
            .background(
                Brush.horizontalGradient(
                    0f to c1,
                    0.70f to c2,
                    1f to AppColors.Grey18,
                ),
            )
            .border(1.dp, Color.White.copy(alpha = 0.07f), shape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { onTap() },
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(data.progress.coerceIn(0f, 1f))
                .background(Color.White.copy(alpha = 0.06f)),
        )
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Spacer(Modifier.width(FluidPlayerGeometry.miniArtLeft))
            MiniArtwork(
                model = data.artworkModel,
                size = artSize,
                cornerRadius = artSize / 2f,
                isPlaying = data.isPlaying,
                hideArtwork = hideArtwork,
                onPositioned = onArtworkPositioned,
            )
            Spacer(Modifier.width(AppSpacing.s12))
            MiniTrackInfo(
                title = data.title,
                artist = data.artist,
                compact = compact,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(AppSpacing.s8))
            Row(
                modifier = Modifier
                    .width(if (compact) 96.dp else 104.dp)
                    .fillMaxHeight(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MiniPlayPauseButton(
                    isPlaying = data.isPlaying,
                    isBuffering = data.isBuffering,
                    iconSize = iconSize,
                    onClick = onPlayPause,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
                MiniNextButton(
                    iconSize = iconSize,
                    onClick = onNext,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
            }
            Spacer(Modifier.width(AppSpacing.s8))
        }
    }
}

/**
 * 04 · Bare: no capsule; `56.dp` row (`48.dp` compact), `8.dp`-rounded `46.dp` (`40.dp`) art,
 * `44.dp` Play/Next tap targets (`20.s`), `4.dp` below: `2.dp` white progress bar over `white@0.12`.
 */
@Composable
private fun BareMiniPlayer(
    data: MiniPlayerData,
    compact: Boolean,
    useBlur: Boolean,
    blurSigma: Float,
    hideArtwork: Boolean,
    onTap: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onArtworkPositioned: ((Rect) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val rowH = if (compact) 48.dp else 56.dp
    val artSize = if (compact) 40.dp else 46.dp
    val shape = RoundedCornerShape(AppRadius.lg)
    val activeBlur = useBlur && supportsPlatformBlur() && blurSigma > 0f

    Box(modifier = modifier.fillMaxWidth()) {
        if (activeBlur) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clip(shape)
                    .blur(blurSigma.coerceIn(0f, 32f).dp)
                    .background(Color.Black.copy(alpha = 0.16f)),
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.s5)
                .subtlePressScale(pressedScale = 0.985f)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { onTap() },
            verticalArrangement = Arrangement.Center,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(rowH),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Spacer(Modifier.width(AppSpacing.s6))
                MiniArtwork(
                    model = data.artworkModel,
                    size = artSize,
                    cornerRadius = 8.dp,
                    isPlaying = data.isPlaying,
                    hideArtwork = hideArtwork,
                    onPositioned = onArtworkPositioned,
                )
                Spacer(Modifier.width(AppSpacing.s12))
                MiniTrackInfo(
                    title = data.title,
                    artist = data.artist,
                    compact = compact,
                    modifier = Modifier.weight(1f),
                )
                MiniPlayPauseButton(
                    isPlaying = data.isPlaying,
                    isBuffering = data.isBuffering,
                    iconSize = 20.s,
                    onClick = onPlayPause,
                    modifier = Modifier
                        .width(44.dp)
                        .fillMaxHeight(),
                )
                MiniNextButton(
                    iconSize = 20.s,
                    onClick = onNext,
                    modifier = Modifier
                        .width(44.dp)
                        .fillMaxHeight(),
                )
            }
            Spacer(Modifier.height(AppSpacing.s4))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .clip(RoundedCornerShape(1.dp))
                    .background(Color.White.copy(alpha = 0.12f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(data.progress.coerceIn(0f, 1f))
                        .background(Color.White),
                )
            }
        }
    }
}
