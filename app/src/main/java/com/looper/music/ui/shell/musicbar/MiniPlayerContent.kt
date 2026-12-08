package com.looper.music.ui.shell.musicbar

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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.ColorUtils
import coil3.compose.AsyncImage
import com.looper.music.core.defaults.MusicBarStyle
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
            modifier = modifier.then(swipeModifier),
        )
        MusicBarStyle.Sections -> SectionsMiniPlayer(
            data = data,
            compact = compact,
            frosted = frostedMusicBar && !isFluidMoving,
            onTap = onTap,
            onPlayPause = onPlayPause,
            onNext = onNext,
            modifier = modifier.then(swipeModifier),
        )
        MusicBarStyle.ArtGlow -> ArtglowMiniPlayer(
            data = data,
            compact = compact,
            onTap = onTap,
            onPlayPause = onPlayPause,
            onNext = onNext,
            modifier = modifier.then(swipeModifier),
        )
        MusicBarStyle.Bare -> BareMiniPlayer(
            data = data,
            compact = compact,
            onTap = onTap,
            onPlayPause = onPlayPause,
            onNext = onNext,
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
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(Color(0xFF1E1E1E)),
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(
            model = model,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        if (isPlaying) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(3.dp)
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
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = title,
            fontFamily = AppFonts.family(AppFonts.DM_SANS),
            fontSize = 13.6.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(1.dp))
        Text(
            text = artist,
            fontFamily = AppFonts.family(AppFonts.DM_SANS),
            fontSize = 11.05.sp,
            fontWeight = FontWeight.Normal,
            color = Color.White.copy(alpha = 0.65f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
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
            .clip(CircleShape)
            .clickable {
                TouchHaptics.light(view)
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        if (isBuffering) {
            CircularProgressIndicator(
                modifier = Modifier.size(iconSize + 4.dp),
                strokeWidth = 2.dp,
                color = Color.White,
            )
        } else {
            LooperAssetIcon(
                assetPath = if (isPlaying) AppIcons.pause else AppIcons.play,
                tint = Color.White,
                size = iconSize,
            )
        }
    }
}

@Composable
private fun PillMiniPlayer(
    data: MiniPlayerData,
    compact: Boolean,
    frosted: Boolean,
    onTap: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val h = if (compact) 56.dp else 66.dp
    val artSize = if (compact) 40.dp else 47.dp
    val bg = if (frosted) Color(0x0DFFFFFF) else Color(0x80262626)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 15.dp)
            .height(h)
            .clip(RoundedCornerShape(33.dp))
            .background(bg)
            .border(1.2.dp, Color.White.copy(alpha = 0.05f), RoundedCornerShape(33.dp))
            .clickable { onTap() }
            .padding(start = 11.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MiniArtwork(
            model = data.artworkModel,
            size = artSize,
            cornerRadius = artSize / 2f,
            isPlaying = data.isPlaying,
        )
        Spacer(Modifier.width(12.dp))
        MiniTrackInfo(
            title = data.title,
            artist = data.artist,
            modifier = Modifier.weight(1f),
        )
        Box(
            modifier = Modifier
                .padding(vertical = 14.dp)
                .width(1.dp)
                .fillMaxHeight()
                .background(Color.White.copy(alpha = 0.15f)),
        )
        Row(
            modifier = Modifier.width(if (compact) 96.dp else 104.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MiniPlayPauseButton(
                isPlaying = data.isPlaying,
                isBuffering = data.isBuffering,
                onClick = onPlayPause,
                modifier = Modifier.size(40.dp),
            )
            Box(
                modifier = Modifier
                    .size(40.dp)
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
private fun SectionsMiniPlayer(
    data: MiniPlayerData,
    compact: Boolean,
    frosted: Boolean,
    onTap: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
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
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val h = if (compact) 48.dp else 56.dp

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 15.dp)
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
