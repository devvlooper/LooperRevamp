package com.looper.music.ui.shell.musicbar

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.ColorUtils
import coil3.compose.AsyncImage
import com.looper.music.core.defaults.MusicBarStyle
import com.looper.music.core.motion.SubtleElementChange
import com.looper.music.core.motion.SubtleZoomSwap
import com.looper.music.core.motion.subtlePressScale
import com.looper.music.core.theme.AppFonts
import com.looper.music.core.theme.AppIcons
import com.looper.music.core.theme.LooperAssetIcon
import com.looper.music.core.theme.LooperPlayingGif
import com.looper.music.platform.TouchHaptics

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
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    var dragAccum by remember { mutableFloatStateOf(0f) }

    val swipeModifier = Modifier.pointerInput(Unit) {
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

    when (style) {
        MusicBarStyle.Pill -> PillMiniPlayer(
            data = data,
            compact = compact,
            frosted = frostedMusicBar,
            onTap = onTap,
            onPlayPause = onPlayPause,
            onNext = onNext,
            onArtworkPositioned = onArtworkPositioned,
            modifier = modifier.then(swipeModifier),
        )
        MusicBarStyle.Sections -> SectionsMiniPlayer(
            data = data,
            compact = compact,
            frosted = frostedMusicBar && !isFluidMoving,
            onTap = onTap,
            onPlayPause = onPlayPause,
            onNext = onNext,
            onArtworkPositioned = onArtworkPositioned,
            modifier = modifier.then(swipeModifier),
        )
        MusicBarStyle.ArtGlow -> ArtglowMiniPlayer(
            data = data,
            compact = compact,
            onTap = onTap,
            onPlayPause = onPlayPause,
            onNext = onNext,
            onArtworkPositioned = onArtworkPositioned,
            modifier = modifier.then(swipeModifier),
        )
        MusicBarStyle.Bare -> BareMiniPlayer(
            data = data,
            compact = compact,
            onTap = onTap,
            onPlayPause = onPlayPause,
            onNext = onNext,
            onArtworkPositioned = onArtworkPositioned,
            modifier = modifier.then(swipeModifier),
        )
    }
}

@Composable
private fun MiniArtwork(
    model: Any?,
    size: Dp,
    cornerRadius: Dp,
    isPlaying: Boolean,
    showPlayingBadge: Boolean = true,
    onPositioned: ((Rect) -> Unit)? = null,
) {
    Box(
        modifier = Modifier
            .size(size)
            .onGloballyPositioned { coords -> onPositioned?.invoke(coords.boundsInRoot()) }
            .clip(RoundedCornerShape(cornerRadius))
            .background(Color(0xFF1E1E1E)),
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

@Composable
private fun MiniTrackInfo(
    title: String,
    artist: String,
    modifier: Modifier = Modifier,
) {
    SubtleElementChange(
        targetState = title to artist,
        durationMs = 200,
        modifier = modifier,
        label = "miniTrackInfoSwap",
    ) { (trackTitle, trackArtist) ->
        Column(
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = trackTitle,
                fontFamily = AppFonts.family(AppFonts.DM_SANS),
                fontSize = 13.6.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(1.dp))
            Text(
                text = trackArtist,
                fontFamily = AppFonts.family(AppFonts.DM_SANS),
                fontSize = 11.05.sp,
                fontWeight = FontWeight.Normal,
                color = Color.White.copy(alpha = 0.65f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun MiniPlayPauseButton(
    isPlaying: Boolean,
    isBuffering: Boolean,
    iconSize: Dp = 14.45.dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    Box(
        modifier = modifier
            .subtlePressScale(pressedScale = 0.88f)
            .clip(CircleShape)
            .clickable {
                TouchHaptics.light(view)
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        SubtleZoomSwap(
            targetState = isBuffering to isPlaying,
            durationMs = 160,
            enterScale = 0.78f,
            exitScale = 0.78f,
            label = "miniPlayPauseSwap",
        ) { (buffering, playing) ->
            if (buffering) {
                CircularProgressIndicator(
                    modifier = Modifier.size(iconSize + 4.dp),
                    strokeWidth = 2.dp,
                    color = Color.White,
                )
            } else {
                LooperAssetIcon(
                    assetPath = if (playing) AppIcons.pause else AppIcons.play,
                    tint = Color.White,
                    size = iconSize,
                )
            }
        }
    }
}

private const val SVG_MINI_PLAY_PATH =
    "M277.334 25.7216C278.862 25.0135 280.832 26.1441 284.773 28.4063C288.714 30.6687 290.684 31.8004 290.831 33.4699C290.847 33.6564 290.847 33.844 290.831 34.0305C290.684 35.6999 288.714 36.8317 284.773 39.094C280.832 41.3562 278.862 42.4868 277.334 41.7788C277.164 41.6996 277 41.6055 276.845 41.498C275.465 40.5367 275.465 38.2741 275.465 33.7497C275.465 29.2255 275.465 26.9636 276.845 26.0024C277 25.8949 277.164 25.8008 277.334 25.7216Z"
private const val SVG_MINI_NEXT_RIGHT_PATH =
    "M335.213 26.7981C336.595 26.163 338.379 27.1771 341.946 29.206C345.514 31.235 347.297 32.2501 347.43 33.7474C347.445 33.9147 347.445 34.0829 347.43 34.2502C347.297 35.7475 345.514 36.7626 341.946 38.7916C338.379 40.8205 336.595 41.8345 335.213 41.1995C335.058 41.1285 334.91 41.044 334.77 40.9476C333.52 40.0855 333.52 38.0562 333.52 33.9983C333.52 29.9407 333.52 27.9121 334.77 27.0499C334.91 26.9535 335.058 26.8691 335.213 26.7981Z"
private const val SVG_MINI_NEXT_LEFT_PATH =
    "M322.458 26.3864C323.927 25.7151 325.823 26.7873 329.613 28.9322C330.718 29.5574 331.661 30.0925 332.447 30.5748C332.406 31.5247 332.406 32.6566 332.406 33.9983C332.406 35.3402 332.406 36.4722 332.447 37.4223C331.661 37.9046 330.718 38.4401 329.613 39.0654C325.823 41.2102 323.927 42.2824 322.458 41.6111C322.294 41.5361 322.137 41.4465 321.988 41.3447C320.66 40.4333 320.66 38.2881 320.66 33.9983C320.66 29.7088 320.66 27.5643 321.988 26.6529C322.137 26.551 322.294 26.4615 322.458 26.3864Z"

/**
 * Matches `docs/Music_bar/Music_bar_01.svg` (372x66, rx=15, fill=#181819 w/ subtle frosted veil,
 * 47x47 rx=7 artwork at x=11,y=9, right-edge-faded title + white@0.5 artist at x=69,
 * rounded Play/Pause icon & double-triangle Next icon).
 */
@Composable
private fun PillMiniPlayer(
    data: MiniPlayerData,
    compact: Boolean,
    frosted: Boolean,
    onTap: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onArtworkPositioned: ((Rect) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val h = if (compact) 56.dp else 66.dp
    val artSize = if (compact) 40.dp else 47.dp
    val artCorner = if (compact) 6.dp else 7.dp
    val bg = if (frosted) Color(0xEB181819) else Color(0xFF181819)
    val iconScale = if (compact) 0.88f else 1f

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 15.dp)
            .height(h)
            .subtlePressScale(pressedScale = 0.985f)
            .clip(RoundedCornerShape(15.dp))
            .background(bg)
            .clickable { onTap() }
            .padding(start = 11.dp, end = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MiniArtwork(
            model = data.artworkModel,
            size = artSize,
            cornerRadius = artCorner,
            isPlaying = data.isPlaying,
            showPlayingBadge = false,
            onPositioned = onArtworkPositioned,
        )
        Spacer(Modifier.width(11.dp))
        SubtleElementChange(
            targetState = data.title to data.artist,
            durationMs = 200,
            modifier = Modifier
                .weight(1f)
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    drawRect(
                        brush = Brush.horizontalGradient(
                            0f to Color.White,
                            0.88f to Color.White,
                            0.99f to Color.Transparent,
                            1f to Color.Transparent,
                        ),
                        blendMode = BlendMode.DstIn,
                    )
                },
            label = "musicBar01TrackInfo",
        ) { (trackTitle, trackArtist) ->
            Column(verticalArrangement = Arrangement.Center) {
                Text(
                    text = trackTitle,
                    fontFamily = AppFonts.family(AppFonts.DM_SANS),
                    fontSize = if (compact) 13.sp else 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    softWrap = false,
                )
                Spacer(Modifier.height(1.dp))
                Text(
                    text = trackArtist,
                    fontFamily = AppFonts.family(AppFonts.DM_SANS),
                    fontSize = if (compact) 12.sp else 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White.copy(alpha = 0.50f),
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
        Spacer(Modifier.width(6.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .subtlePressScale(pressedScale = 0.88f)
                    .clip(CircleShape)
                    .clickable {
                        TouchHaptics.light(view)
                        onPlayPause()
                    },
                contentAlignment = Alignment.Center,
            ) {
                SubtleZoomSwap(
                    targetState = data.isBuffering to data.isPlaying,
                    durationMs = 160,
                    enterScale = 0.78f,
                    exitScale = 0.78f,
                    label = "musicBar01PlayPauseSwap",
                ) { (buffering, playing) ->
                    if (buffering) {
                        CircularProgressIndicator(
                            modifier = Modifier.size((18f * iconScale).dp),
                            strokeWidth = 2.dp,
                            color = Color.White,
                        )
                    } else if (playing) {
                        Canvas(
                            modifier = Modifier
                                .width((14.5f * iconScale).dp)
                                .height((16f * iconScale).dp),
                        ) {
                            val barW = size.width * 0.31f
                            val corner = CornerRadius(barW * 0.42f, barW * 0.42f)
                            drawRoundRect(
                                color = Color.White,
                                topLeft = Offset.Zero,
                                size = Size(barW, size.height),
                                cornerRadius = corner,
                            )
                            drawRoundRect(
                                color = Color.White,
                                topLeft = Offset(size.width - barW, 0f),
                                size = Size(barW, size.height),
                                cornerRadius = corner,
                            )
                        }
                    } else {
                        val playPath = remember { PathParser().parsePathString(SVG_MINI_PLAY_PATH).toPath() }
                        Canvas(
                            modifier = Modifier
                                .width((15.38f * iconScale).dp)
                                .height((16.6f * iconScale).dp),
                        ) {
                            val sx = size.width / 15.382f
                            val sy = size.height / 16.6f
                            withTransform({
                                scale(sx, sy, pivot = Offset.Zero)
                                translate(left = -275.465f, top = -25.45f)
                            }) {
                                drawPath(playPath, color = Color.White)
                            }
                        }
                    }
                }
            }
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .subtlePressScale(pressedScale = 0.88f)
                    .clip(CircleShape)
                    .clickable {
                        TouchHaptics.light(view)
                        onNext()
                    },
                contentAlignment = Alignment.Center,
            ) {
                val nextRightPath = remember { PathParser().parsePathString(SVG_MINI_NEXT_RIGHT_PATH).toPath() }
                val nextLeftPath = remember { PathParser().parsePathString(SVG_MINI_NEXT_LEFT_PATH).toPath() }
                Canvas(modifier = Modifier.size((27.9f * iconScale).dp)) {
                    val sx = size.width / 27.8974f
                    val sy = size.height / 27.8974f
                    withTransform({
                        scale(sx, sy, pivot = Offset.Zero)
                        translate(left = -320.1f, top = -20.0508f)
                    }) {
                        drawPath(nextRightPath, color = Color.White)
                        drawPath(nextLeftPath, color = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionsMiniPlayer(
    data: MiniPlayerData,
    compact: Boolean,
    frosted: Boolean,
    onTap: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onArtworkPositioned: ((Rect) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val h = if (compact) 56.dp else 66.dp
    val artSize = if (compact) 40.dp else 47.dp
    val glassBg = if (frosted) Color(0x0DFFFFFF) else Color(0x80262626)
    val infoShape = RoundedCornerShape(topStart = 32.dp, bottomStart = 32.dp, topEnd = 12.dp, bottomEnd = 12.dp)
    val playShape = RoundedCornerShape(12.dp)
    val nextShape = RoundedCornerShape(topStart = 12.dp, bottomStart = 12.dp, topEnd = 32.dp, bottomEnd = 32.dp)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 15.dp)
            .height(h),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .subtlePressScale(pressedScale = 0.985f)
                .clip(infoShape)
                .background(glassBg)
                .border(1.dp, Color.White.copy(alpha = 0.06f), infoShape)
                .clickable { onTap() }
                .padding(horizontal = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MiniArtwork(
                model = data.artworkModel,
                size = artSize,
                cornerRadius = artSize / 2f,
                isPlaying = data.isPlaying,
                onPositioned = onArtworkPositioned,
            )
            Spacer(Modifier.width(10.dp))
            MiniTrackInfo(
                title = data.title,
                artist = data.artist,
                modifier = Modifier.weight(1f),
            )
        }

        MiniPlayPauseButton(
            isPlaying = data.isPlaying,
            isBuffering = data.isBuffering,
            iconSize = 15.3.dp,
            onClick = onPlayPause,
            modifier = Modifier
                .width(60.dp)
                .fillMaxHeight()
                .clip(playShape)
                .background(if (frosted) Color.White.copy(alpha = 0.12f) else Color(0xFF2B2B2B))
                .border(1.dp, Color.White.copy(alpha = 0.06f), playShape),
        )

        Box(
            modifier = Modifier
                .width(56.dp)
                .fillMaxHeight()
                .clip(nextShape)
                .background(glassBg)
                .border(1.dp, Color.White.copy(alpha = 0.06f), nextShape)
                .clickable {
                    TouchHaptics.light(view)
                    onNext()
                },
            contentAlignment = Alignment.Center,
        ) {
            LooperAssetIcon(
                assetPath = AppIcons.miniNext,
                tint = Color.White,
                size = 14.45.dp,
            )
        }
    }
}

@Composable
private fun ArtglowMiniPlayer(
    data: MiniPlayerData,
    compact: Boolean,
    onTap: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onArtworkPositioned: ((Rect) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val h = if (compact) 56.dp else 66.dp
    val artSize = if (compact) 40.dp else 47.dp
    val c1 = remember(data.primaryColor) { hslDarken(data.primaryColor, 0.15f) }
    val c2 = remember(data.primaryColor) { hslDarken(data.primaryColor, 0.11f, 0.7f) }
    val shape = RoundedCornerShape(32.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 15.dp)
            .height(h)
            .subtlePressScale(pressedScale = 0.985f)
            .clip(shape)
            .background(
                Brush.horizontalGradient(
                    0f to c1,
                    0.70f to c2,
                    1f to Color(0xFF181818),
                ),
            )
            .border(1.dp, Color.White.copy(alpha = 0.07f), shape)
            .clickable { onTap() },
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(data.progress.coerceIn(0f, 1f))
                .background(Color.White.copy(alpha = 0.06f)),
        )
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 11.dp, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MiniArtwork(
                model = data.artworkModel,
                size = artSize,
                cornerRadius = artSize / 2f,
                isPlaying = data.isPlaying,
                onPositioned = onArtworkPositioned,
            )
            Spacer(Modifier.width(12.dp))
            MiniTrackInfo(
                title = data.title,
                artist = data.artist,
                modifier = Modifier.weight(1f),
            )
            MiniPlayPauseButton(
                isPlaying = data.isPlaying,
                isBuffering = data.isBuffering,
                onClick = onPlayPause,
                modifier = Modifier.size(42.dp),
            )
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .clickable {
                        TouchHaptics.light(view)
                        onNext()
                    },
                contentAlignment = Alignment.Center,
            ) {
                LooperAssetIcon(
                    assetPath = AppIcons.miniNext,
                    tint = Color.White,
                    size = 14.45.dp,
                )
            }
        }
    }
}

@Composable
private fun BareMiniPlayer(
    data: MiniPlayerData,
    compact: Boolean,
    onTap: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onArtworkPositioned: ((Rect) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val h = if (compact) 48.dp else 56.dp

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 15.dp)
            .subtlePressScale(pressedScale = 0.985f)
            .clickable { onTap() },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(h),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MiniArtwork(
                model = data.artworkModel,
                size = 46.dp,
                cornerRadius = 8.dp,
                isPlaying = data.isPlaying,
                onPositioned = onArtworkPositioned,
            )
            Spacer(Modifier.width(12.dp))
            MiniTrackInfo(
                title = data.title,
                artist = data.artist,
                modifier = Modifier.weight(1f),
            )
            MiniPlayPauseButton(
                isPlaying = data.isPlaying,
                isBuffering = data.isBuffering,
                iconSize = 17.dp,
                onClick = onPlayPause,
                modifier = Modifier.size(44.dp),
            )
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .clickable {
                        TouchHaptics.light(view)
                        onNext()
                    },
                contentAlignment = Alignment.Center,
            ) {
                LooperAssetIcon(
                    assetPath = AppIcons.miniNext,
                    tint = Color.White,
                    size = 17.dp,
                )
            }
        }
        Spacer(Modifier.height(4.dp))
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
