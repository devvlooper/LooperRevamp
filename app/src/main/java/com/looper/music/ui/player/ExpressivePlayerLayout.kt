package com.looper.music.ui.player

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.core.defaults.PlayerStyle
import com.looper.music.core.defaults.RepeatMode
import com.looper.music.core.theme.AppFonts
import com.looper.music.data.db.SongEntity
import com.looper.music.playback.PlaybackUiState
import com.looper.music.playback.dsp.SpectrumFrame

/**
 * Group C — 4 Material 3 Expressive Layouts (`390 x 844` canvas):
 * `M3Wavy`, `M3Scallop`, `M3Clover`, `M3Burst`.
 */
@Composable
fun ExpressivePlayerLayout(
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
    onOpenSongMenu: () -> Unit,
    onOpenQualityDetails: () -> Unit,
) {
    val duration = state.durationMs.coerceAtLeast(1L)
    val fraction = (state.positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    val context = LocalContext.current
    val stackSansText = remember { AppFonts.loadFontFamily(context.assets, AppFonts.STACK_SANS_TEXT) }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val m = ExpressiveFrameMetrics(maxWidth.value, maxHeight.value)
        val s = m.s

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = (20f * s).dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Dismiss", tint = Color.White)
                }
                QualityBadge(song = song, onClick = onOpenQualityDetails)
                IconButton(onClick = onOpenSongMenu) {
                    Icon(Icons.Rounded.MoreHoriz, contentDescription = "More", tint = Color.White)
                }
            }

            Spacer(Modifier.height((10f * s).dp))

            // Artwork per M3 Expressive style
            when (style) {
                PlayerStyle.M3Clover -> {
                    ArtworkVisualizer(
                        type = visualizerType,
                        frame = spectrumFrame,
                        artworkColor = accentColor,
                        themeColor = accentColor,
                    ) {
                        CounterSpinningCloverArt(
                            isPlaying = state.isPlaying,
                            size = (292f * s * artScale).dp,
                        ) {
                            GestureArtwork(
                                artworkPath = song.artworkPath,
                                title = song.title,
                                isPlaying = state.isPlaying,
                                hasPrevious = state.queue.size > 1,
                                hasNext = state.queue.size > 1,
                                modifier = Modifier.fillMaxSize(),
                                onTap = onOpenLyrics,
                                onDoubleTapSeek = { delta -> onSeek((state.positionMs + delta).coerceIn(0L, duration)) },
                                onSwipeNext = onNext,
                                onSwipePrevious = onPrevious,
                                onLongPress = onOpenSongMenu,
                                onExtendedHold = onOpenStylePicker,
                            )
                        }
                    }
                }
                else -> {
                    val shape = when (style) {
                        PlayerStyle.M3Scallop -> ScallopEdgeShape
                        PlayerStyle.M3Burst -> BurstArtShape
                        else -> RoundedCornerShape((28f * s).dp)
                    }
                    val artSize = when (style) {
                        PlayerStyle.M3Scallop -> (350f * s * artScale).dp
                        PlayerStyle.M3Burst -> (290f * s * artScale).dp
                        else -> (334f * s * artScale).dp
                    }
                    ArtworkVisualizer(
                        type = visualizerType,
                        frame = spectrumFrame,
                        artworkColor = accentColor,
                        themeColor = accentColor,
                        modifier = Modifier.size(artSize),
                    ) {
                        GestureArtwork(
                            artworkPath = song.artworkPath,
                            title = song.title,
                            isPlaying = state.isPlaying,
                            hasPrevious = state.queue.size > 1,
                            hasNext = state.queue.size > 1,
                            shape = shape,
                            modifier = Modifier.fillMaxSize(),
                            onTap = onOpenLyrics,
                            onDoubleTapSeek = { delta -> onSeek((state.positionMs + delta).coerceIn(0L, duration)) },
                            onSwipeNext = onNext,
                            onSwipePrevious = onPrevious,
                            onLongPress = onOpenSongMenu,
                            onExtendedHold = onOpenStylePicker,
                        )
                    }
                }
            }

            if (style == PlayerStyle.M3Burst) {
                Spacer(Modifier.height((10f * s).dp))
                AudioSpecStrip(song = song, accentColor = accentColor)
            }

            Spacer(Modifier.weight(1f))

            // Title & Artist
            val centered = style == PlayerStyle.M3Clover
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
                ) {
                    val titleSp = when (style) {
                        PlayerStyle.M3Scallop -> 42f * s
                        PlayerStyle.M3Wavy -> 34f * s
                        PlayerStyle.M3Clover -> 32f * s
                        else -> 28f * s
                    }
                    Text(
                        text = song.title,
                        color = Color.White,
                        fontFamily = stackSansText,
                        fontSize = titleSp.sp,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = if (centered) TextAlign.Center else TextAlign.Start,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = song.artist ?: "Unknown Artist",
                        color = Color.White.copy(alpha = 0.65f),
                        fontSize = (16f * s).sp,
                        textAlign = if (centered) TextAlign.Center else TextAlign.Start,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (!centered) {
                    FavoriteButtonWithGlow(isFavorite = song.isFavorite, onToggle = { onToggleFavorite(song) })
                }
            }

            Spacer(Modifier.height((14f * s).dp))

            // Seek bar
            when (style) {
                PlayerStyle.M3Scallop -> M3GappedSeekRow(
                    positionMs = state.positionMs,
                    durationMs = duration,
                    onSeek = onSeek,
                    accentColor = accentColor,
                    barHeight = (18f * s).dp,
                    thumbHeight = (40f * s).dp,
                )
                PlayerStyle.M3Clover -> M3GappedSeekRow(
                    positionMs = state.positionMs,
                    durationMs = duration,
                    onSeek = onSeek,
                    accentColor = accentColor,
                    barHeight = (12f * s).dp,
                    thumbHeight = (34f * s).dp,
                )
                else -> SquigglySlider(
                    value = fraction,
                    onValueChange = { f -> onSeek((f * duration).toLong()) },
                    isPlaying = state.isPlaying,
                    accentColor = accentColor,
                    amplitudeDp = (4f * s).dp,
                    strokeWidthDp = (6f * s).dp,
                )
            }

            Spacer(Modifier.height((16f * s).dp))

            // Transport
            when (style) {
                PlayerStyle.M3Wavy -> {
                    val playRadius by animateDpAsState(
                        targetValue = if (state.isPlaying) (28f * s).dp else (44f * s).dp,
                        label = "m3wavy_play_r",
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size((72f * s).dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.12f))
                                .clickable(onClick = onPrevious),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", tint = Color.White, modifier = Modifier.size(30.dp))
                        }
                        Spacer(Modifier.width((12f * s).dp))
                        Box(
                            modifier = Modifier
                                .width((128f * s).dp)
                                .height((88f * s).dp)
                                .clip(RoundedCornerShape(playRadius))
                                .background(accentColor)
                                .clickable(onClick = onPlayPause),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = "Play/Pause",
                                tint = Color.Black,
                                modifier = Modifier.size(38.dp),
                            )
                        }
                        Spacer(Modifier.width((12f * s).dp))
                        Box(
                            modifier = Modifier
                                .size((72f * s).dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.12f))
                                .clickable(onClick = onNext),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.SkipNext, contentDescription = "Next", tint = Color.White, modifier = Modifier.size(30.dp))
                        }
                    }
                }
                PlayerStyle.M3Scallop -> {
                    Row(
                        modifier = Modifier.fillMaxWidth().height((80f * s).dp),
                        horizontalArrangement = Arrangement.spacedBy((4f * s).dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(10f)
                                .fillMaxSize()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color.White.copy(alpha = 0.12f))
                                .clickable(onClick = onPrevious),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", tint = Color.White, modifier = Modifier.size(30.dp))
                        }
                        Box(
                            modifier = Modifier
                                .weight(17f)
                                .fillMaxSize()
                                .clip(RoundedCornerShape(40.dp))
                                .background(accentColor)
                                .clickable(onClick = onPlayPause),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = "Play/Pause",
                                tint = Color.Black,
                                modifier = Modifier.size(36.dp),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .weight(10f)
                                .fillMaxSize()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color.White.copy(alpha = 0.12f))
                                .clickable(onClick = onNext),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.SkipNext, contentDescription = "Next", tint = Color.White, modifier = Modifier.size(30.dp))
                        }
                    }
                }
                PlayerStyle.M3Clover -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height((84f * s).dp)
                            .clip(RoundedCornerShape((42f * s).dp))
                            .background(Color.White.copy(alpha = 0.10f))
                            .padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = onToggleShuffle) {
                            Icon(
                                Icons.Rounded.Shuffle,
                                contentDescription = "Shuffle",
                                tint = if (state.shuffleEnabled) accentColor else Color.White.copy(alpha = 0.7f),
                            )
                        }
                        IconButton(onClick = onPrevious) {
                            Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", tint = Color.White, modifier = Modifier.size(30.dp))
                        }
                        Box(
                            modifier = Modifier
                                .size((64f * s).dp)
                                .clip(CircleShape)
                                .background(accentColor)
                                .clickable(onClick = onPlayPause),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = "Play/Pause",
                                tint = Color.Black,
                                modifier = Modifier.size(32.dp),
                            )
                        }
                        IconButton(onClick = onNext) {
                            Icon(Icons.Rounded.SkipNext, contentDescription = "Next", tint = Color.White, modifier = Modifier.size(30.dp))
                        }
                        IconButton(onClick = onCycleRepeat) {
                            Icon(
                                if (state.repeatMode == RepeatMode.One) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                                contentDescription = "Repeat",
                                tint = if (state.repeatMode != RepeatMode.Off) accentColor else Color.White.copy(alpha = 0.7f),
                            )
                        }
                    }
                }
                PlayerStyle.M3Burst -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = onPrevious) {
                            Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", tint = Color.White, modifier = Modifier.size(34.dp))
                        }
                        SpinningBurstPlayButton(
                            isPlaying = state.isPlaying,
                            accent = accentColor,
                            onAccent = Color.Black,
                            onClick = onPlayPause,
                            modifier = Modifier.size((104f * s).dp),
                        )
                        IconButton(onClick = onNext) {
                            Icon(Icons.Rounded.SkipNext, contentDescription = "Next", tint = Color.White, modifier = Modifier.size(34.dp))
                        }
                    }
                }
                else -> Unit
            }

            Spacer(Modifier.height((14f * s).dp))
            SegmentedUtilityRow(
                shuffleEnabled = state.shuffleEnabled,
                repeatMode = state.repeatMode,
                accentColor = accentColor,
                onToggleShuffle = onToggleShuffle,
                onCycleRepeat = onCycleRepeat,
                onOpenQueue = onOpenQueue,
                onOpenLyrics = onOpenLyrics,
                height = (48f * s).dp,
            )
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun AudioSpecStrip(
    song: SongEntity,
    accentColor: Color,
) {
    val ext = song.filePath.substringAfterLast('.', "AUDIO").uppercase()
    val depthOrBr = song.bitDepth?.takeIf { it > 0 }?.let { "${it}-bit" }
        ?: song.bitrate?.takeIf { it > 0 }?.let { "${it} kbps" }
        ?: "Lossy"
    val rate = song.sampleRate?.takeIf { it > 0 }?.let { "${it / 1000f} kHz".replace(".0 kHz", " kHz") } ?: "44.1 kHz"

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.08f))
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SpecCell("FORMAT", ext, accentColor)
        SpecCell("DEPTH", depthOrBr, accentColor)
        SpecCell("RATE", rate, accentColor)
    }
}

@Composable
private fun SpecCell(label: String, value: String, accentColor: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = accentColor, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Text(value, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}
