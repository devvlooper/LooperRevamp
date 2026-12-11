package com.looper.music.ui.player

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.core.defaults.PlayerStyle
import com.looper.music.core.theme.AppFonts
import com.looper.music.data.db.SongEntity
import com.looper.music.playback.PlaybackUiState
import com.looper.music.playback.dsp.SpectrumFrame

/**
 * Group A — 6 Figma-frame layouts (`402 x 874` canvas):
 * `Arc`, `Disc`, `Card`, `Capsule`, `Asymmetric`, `Fullbleed`.
 */
@Composable
fun StyledPlayerLayout(
    style: PlayerStyle,
    song: SongEntity,
    state: PlaybackUiState,
    accentColor: Color,
    artScale: Float = 1f,
    visualizerType: ArtworkVisualizerType = ArtworkVisualizerType.NONE,
    spectrumFrame: SpectrumFrame = SpectrumFrame(),
    onDismiss: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleFavorite: (SongEntity) -> Unit,
    onOpenLyrics: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenStylePicker: () -> Unit,
    onOpenGestureTips: () -> Unit,
    onOpenSongMenu: () -> Unit,
    onOpenQualityDetails: () -> Unit,
) {
    var showExtras by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val stackSansText = remember { AppFonts.loadFontFamily(context.assets, AppFonts.STACK_SANS_TEXT) }
    val duration = state.durationMs.coerceAtLeast(1L)
    val fraction = (state.positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val m = FigmaFrameMetrics(maxWidth.value, maxHeight.value)
        val s = m.s
        val sx = m.sx
        val cx = (FigmaFrameMetrics.CONTROLS_X * sx).dp
        val hitSize = (60f * s).dp

        val discSpin = rememberInfiniteTransition(label = "disc_spin")
        val discAngle by discSpin.animateFloat(
            initialValue = 0f,
            targetValue = if (state.isPlaying && style == PlayerStyle.Disc) 360f else 0f,
            animationSpec = infiniteRepeatable(tween(24_000, easing = LinearEasing), RepeatMode.Restart),
            label = "disc_angle",
        )

        val artShape = when (style) {
            PlayerStyle.Arc -> ArchArtShape
            PlayerStyle.Disc -> CircleShape
            PlayerStyle.Card -> RoundedCornerShape((5f * s).dp)
            PlayerStyle.Capsule -> RoundedCornerShape((102f * s * artScale).dp)
            PlayerStyle.Asymmetric -> RoundedCornerShape(
                topStart = 0.dp,
                topEnd = 0.dp,
                bottomStart = 0.dp,
                bottomEnd = (40f * s).dp,
            )
            PlayerStyle.Fullbleed -> RectangleShape
            else -> RoundedCornerShape(12.dp)
        }

        // Artwork placement per Figma frame
        val artModifier = when (style) {
            PlayerStyle.Arc -> Modifier
                .width((415.885f * sx).dp)
                .height((421f * s).dp)
                .align(Alignment.TopCenter)
                .shadow((35f * s).dp, artShape, clip = false)
            PlayerStyle.Disc -> Modifier
                .padding(top = (62f * s).dp)
                .size((296f * s).dp)
                .align(Alignment.TopCenter)
                .graphicsLayer { rotationZ = discAngle }
                .border(1.5.dp, Color.White.copy(alpha = 0.14f), CircleShape)
            PlayerStyle.Card -> Modifier
                .padding(top = (68f * s).dp)
                .width((346.735f * sx).dp)
                .height((351f * s).dp)
                .align(Alignment.TopCenter)
                .shadow((35f * s).dp, artShape, clip = false)
            PlayerStyle.Capsule -> Modifier
                .padding(top = (62f * s).dp)
                .size((342f * s * artScale).dp)
                .align(Alignment.TopCenter)
                .border(1.dp, Color.White.copy(alpha = 0.12f), artShape)
            PlayerStyle.Asymmetric -> Modifier
                .width((316f * sx).dp)
                .height((412f * s).dp)
                .align(Alignment.TopStart)
                .border(1.dp, Color.White.copy(alpha = 0.10f), artShape)
            PlayerStyle.Fullbleed -> Modifier
                .fillMaxWidth()
                .height((486f * s).dp)
                .align(Alignment.TopCenter)
            else -> Modifier.size((320f * s).dp).align(Alignment.TopCenter)
        }

        ArtworkVisualizer(
            type = visualizerType,
            frame = spectrumFrame,
            artworkColor = accentColor,
            themeColor = accentColor,
            modifier = artModifier,
        ) {
            GestureArtwork(
                artworkPath = song.artworkPath,
                title = song.title,
                isPlaying = state.isPlaying,
                hasPrevious = state.queue.size > 1,
                hasNext = state.queue.size > 1,
                shape = artShape,
                modifier = Modifier.fillMaxSize(),
                onTap = onOpenLyrics,
                onDoubleTapSeek = { delta -> onSeek((state.positionMs + delta).coerceIn(0L, duration)) },
                onSwipeNext = onNext,
                onSwipePrevious = onPrevious,
                onLongPress = onOpenSongMenu,
                onExtendedHold = onOpenStylePicker,
            )
            if (style == PlayerStyle.Fullbleed) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Transparent,
                                0.34f to Color.Transparent,
                                0.68f to Color.Black.copy(alpha = 0.28f),
                                1f to Color.Black,
                            ),
                        ),
                )
            }
        }

        // Top dismiss chevron
        IconButton(
            onClick = onDismiss,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = (14f * sx).dp, top = (44f * s).dp),
        ) {
            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Dismiss", tint = Color.White)
        }

        // Title + Artist + QualityBadge (_BigTitle: left 30*sx, w 260*s, Stack Sans Text w700 42*s -> 24*s, artist 25*s white@0.30)
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = (30f * sx).dp, bottom = m.fromBottom(190f))
                .width((260f * s).dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            val titleSize = when {
                song.title.length > 28 -> (24f * s).sp
                song.title.length > 18 -> (32f * s).sp
                else -> (42f * s).sp
            }
            Text(
                text = song.title,
                color = Color.White,
                fontFamily = stackSansText,
                fontSize = titleSize,
                fontWeight = FontWeight.Bold,
                lineHeight = (titleSize.value * 1.05f).sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = song.artist ?: "Unknown Artist",
                color = Color.White.copy(alpha = 0.30f),
                fontFamily = stackSansText,
                fontSize = (25f * s).sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            QualityBadge(song = song, onClick = onOpenQualityDetails)
        }

        // Seek bar: Arc & Disc use curved Figma ellipse geometry; others use linear SquigglySlider at exact Figma anchors
        when (style) {
            PlayerStyle.Arc -> {
                ArcProgressSeekBar(
                    progress = fraction,
                    activeColor = accentColor,
                    inactiveColor = Color.White.copy(alpha = 0.22f),
                    onSeekFraction = { f -> onSeek((f * duration).toLong()) },
                    centerOffsetDp = Offset(198.5f * sx, (296.5f - 340f) * s),
                    rxDp = 204.25f * sx,
                    ryDp = 150.25f * s,
                    startDeg = 130.7f,
                    endDeg = 45.4f,
                    strokeWidthDp = 6.5f * s,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(top = (340f * s).dp)
                        .fillMaxWidth()
                        .height((130f * s).dp),
                )
            }
            PlayerStyle.Disc -> {
                ArcProgressSeekBar(
                    progress = fraction,
                    activeColor = accentColor,
                    inactiveColor = Color.White.copy(alpha = 0.22f),
                    onSeekFraction = { f -> onSeek((f * duration).toLong()) },
                    centerOffsetDp = Offset(201f * sx, (210f - 250f) * s),
                    rxDp = 168f * s,
                    ryDp = 168f * s,
                    startDeg = 140f,
                    endDeg = 40f,
                    strokeWidthDp = 6.5f * s,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(top = (250f * s).dp)
                        .fillMaxWidth()
                        .height((170f * s).dp),
                )
            }
            PlayerStyle.Fullbleed -> {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = (30f * sx).dp, bottom = m.fromBottom(142f) - (20f * s).dp)
                        .width((260f * s).dp),
                ) {
                    SquigglySlider(
                        value = fraction,
                        onValueChange = { f -> onSeek((f * duration).toLong()) },
                        isPlaying = state.isPlaying,
                        accentColor = accentColor,
                    )
                }
            }
            else -> {
                val topAnchor = if (style == PlayerStyle.Card) 457f else 434f
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = (30f * sx).dp, top = (topAnchor * s).dp)
                        .width((260f * s).dp),
                ) {
                    SquigglySlider(
                        value = fraction,
                        onValueChange = { f -> onSeek((f * duration).toLong()) },
                        isPlaying = state.isPlaying,
                        accentColor = accentColor,
                    )
                }
            }
        }

        // Right Control Column
        val chevronY = when (style) {
            PlayerStyle.Arc, PlayerStyle.Disc -> 401.5f
            PlayerStyle.Card, PlayerStyle.Capsule -> 336f
            PlayerStyle.Asymmetric -> 512f
            PlayerStyle.Fullbleed -> 472.5f
            else -> 336f
        }
        val showStar = style != PlayerStyle.Card && style != PlayerStyle.Capsule

        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .offset(x = cx - hitSize / 2f, y = -m.fromBottom(chevronY))
                .size(hitSize),
            contentAlignment = Alignment.Center,
        ) {
            IconButton(onClick = { showExtras = !showExtras }) {
                Icon(
                    imageVector = if (showExtras) Icons.Rounded.ExpandMore else Icons.Rounded.ExpandLess,
                    contentDescription = "Extras",
                    tint = Color.White,
                )
            }
        }

        if (showStar) {
            val starY = if (style == PlayerStyle.Fullbleed) 407f else 336f
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .offset(x = cx - hitSize / 2f, y = -m.fromBottom(starY))
                    .size(hitSize),
                contentAlignment = Alignment.Center,
            ) {
                FavoriteButtonWithGlow(
                    isFavorite = song.isFavorite,
                    onToggle = { onToggleFavorite(song) },
                )
            }
        }

        val prevY = if (style == PlayerStyle.Fullbleed) 345.5f else 271.5f
        val playY = if (style == PlayerStyle.Fullbleed) 279.5f else 205.5f
        val nextY = if (style == PlayerStyle.Fullbleed) 214.5f else 140.5f

        IconButton(
            onClick = onPrevious,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .offset(x = cx - hitSize / 2f, y = -m.fromBottom(prevY))
                .size(hitSize),
        ) {
            Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", tint = Color.White, modifier = Modifier.size(30.dp))
        }

        IconButton(
            onClick = onPlayPause,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .offset(x = cx - hitSize / 2f, y = -m.fromBottom(playY))
                .size(hitSize),
        ) {
            Icon(
                imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = "Play/Pause",
                tint = Color.White,
                modifier = Modifier.size(36.dp),
            )
        }

        IconButton(
            onClick = onNext,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .offset(x = cx - hitSize / 2f, y = -m.fromBottom(nextY))
                .size(hitSize),
        ) {
            Icon(Icons.Rounded.SkipNext, contentDescription = "Next", tint = Color.White, modifier = Modifier.size(30.dp))
        }

        IconButton(
            onClick = onOpenQueue,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .offset(x = cx - hitSize / 2f, y = -m.fromBottom(74f))
                .size(hitSize),
        ) {
            Icon(Icons.Rounded.QueueMusic, contentDescription = "Queue", tint = Color.White, modifier = Modifier.size(26.dp))
        }

        ExtrasMenuOverlay(
            visible = showExtras,
            scale = s,
            anchorX = cx,
            anchorBottom = m.fromBottom(74f),
            shuffleEnabled = state.shuffleEnabled,
            repeatMode = state.repeatMode,
            accentColor = accentColor,
            onDismiss = { showExtras = false },
            onCycleRepeat = onCycleRepeat,
            onToggleShuffle = onToggleShuffle,
            onTapLyrics = onOpenLyrics,
            onLongPressLyrics = onOpenLyrics,
            onOpenStylePicker = onOpenStylePicker,
            onOpenGestureTips = onOpenGestureTips,
            onOpenSongMenu = onOpenSongMenu,
        )
    }
}

/**
 * 1:1 port of `PlayerLayoutStyle` (`styled_player_layout.dart`).
 */
typealias PlayerLayoutStyle = com.looper.music.core.defaults.PlayerStyle

/**
 * 1:1 port of `StyledLandscapeLayout` (`styled_player_layout.dart`).
 */
@Composable
fun StyledLandscapeLayout(
    style: PlayerLayoutStyle,
    song: com.looper.music.data.db.SongEntity,
    state: PlaybackUiState,
    accentColor: Color,
    onDismiss: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleFavorite: (com.looper.music.data.db.SongEntity) -> Unit,
    onOpenLyrics: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenSongMenu: () -> Unit,
    onOpenStylePicker: () -> Unit,
    onOpenQualityDetails: () -> Unit,
) {
    PlayerLandscapeLayout(
        style = style,
        song = song,
        state = state,
        accentColor = accentColor,
        onDismiss = onDismiss,
        onPlayPause = onPlayPause,
        onNext = onNext,
        onPrevious = onPrevious,
        onSeek = onSeek,
        onToggleShuffle = onToggleShuffle,
        onCycleRepeat = onCycleRepeat,
        onToggleFavorite = onToggleFavorite,
        onOpenLyrics = onOpenLyrics,
        onOpenQueue = onOpenQueue,
        onOpenStylePicker = onOpenStylePicker,
        onOpenSongMenu = onOpenSongMenu,
        onOpenQualityDetails = onOpenQualityDetails,
    )
}

/**
 * 1:1 port of `LyricsLinearSeekRow` (`styled_player_layout.dart`).
 */
@Composable
fun LyricsLinearSeekRow(
    positionMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    accentColor: Color,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val progress = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
    SquigglySlider(
        value = progress,
        onValueChange = { frac -> onSeek((frac * durationMs).toLong()) },
        isPlaying = isPlaying,
        accentColor = accentColor,
        modifier = modifier,
    )
}
