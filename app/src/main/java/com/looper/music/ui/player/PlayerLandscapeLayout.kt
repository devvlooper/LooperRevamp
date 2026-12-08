package com.looper.music.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.core.defaults.PlayerStyle
import com.looper.music.data.db.SongEntity
import com.looper.music.playback.PlaybackUiState
import com.looper.music.playback.dsp.SpectrumFrame

/**
 * Unified Landscape Layout for all 14 [PlayerStyle]s using [PlayerLandscapeMetrics]
 * (`compact = h < 640`, `artWidthFraction = 0.42f`, `maxArtSize = 640.dp`, `maxControlsWidth = 520.dp`).
 */
@Composable
fun PlayerLandscapeLayout(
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

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 16.dp),
    ) {
        val m = PlayerLandscapeMetrics(maxWidth.value, maxHeight.value)
        val artSize = (maxWidth * m.artWidthFraction)
            .coerceAtMost(maxHeight * 0.84f)
            .coerceAtMost(m.maxArtSize) * artScale

        val artShape = when (style) {
            PlayerStyle.Arc -> ArchArtShape
            PlayerStyle.Disc -> CircleShape
            PlayerStyle.M3Scallop -> ScallopEdgeShape
            PlayerStyle.M3Clover -> CloverArtShape
            PlayerStyle.M3Burst -> BurstArtShape
            PlayerStyle.Capsule -> RoundedCornerShape(80.dp)
            PlayerStyle.Asymmetric -> RoundedCornerShape(topStart = 32.dp, bottomEnd = 32.dp)
            else -> RoundedCornerShape(16.dp)
        }

        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(28.dp),
        ) {
            // Left: Artwork
            Box(
                modifier = Modifier
                    .weight(0.44f)
                    .fillMaxHeight(),
                contentAlignment = Alignment.Center,
            ) {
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
                        shape = artShape,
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

            // Right: Controls
            Column(
                modifier = Modifier
                    .weight(0.56f)
                    .widthIn(max = m.maxControlsWidth),
                verticalArrangement = Arrangement.spacedBy(if (m.compact) 10.dp else 16.dp),
            ) {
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

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = song.title,
                            color = Color.White,
                            fontSize = if (m.compact) 20.sp else 24.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = song.artist ?: "Unknown Artist",
                            color = Color.White.copy(alpha = 0.65f),
                            fontSize = if (m.compact) 14.sp else 16.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    FavoriteButtonWithGlow(isFavorite = song.isFavorite, onToggle = { onToggleFavorite(song) })
                }

                if (style == PlayerStyle.Arc || style == PlayerStyle.Disc) {
                    ArcProgressSeekBar(
                        progress = fraction,
                        activeColor = accentColor,
                        inactiveColor = Color.White.copy(alpha = 0.22f),
                        onSeekFraction = { f -> onSeek((f * duration).toLong()) },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    )
                } else {
                    SquigglySlider(
                        value = fraction,
                        onValueChange = { f -> onSeek((f * duration).toLong()) },
                        isPlaying = state.isPlaying,
                        accentColor = accentColor,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onPrevious) {
                        Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", tint = Color.White, modifier = Modifier.size(32.dp))
                    }
                    Box(
                        modifier = Modifier
                            .size(if (m.compact) 56.dp else 68.dp)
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
                        Icon(Icons.Rounded.SkipNext, contentDescription = "Next", tint = Color.White, modifier = Modifier.size(32.dp))
                    }
                }

                SegmentedUtilityRow(
                    shuffleEnabled = state.shuffleEnabled,
                    repeatMode = state.repeatMode,
                    accentColor = accentColor,
                    onToggleShuffle = onToggleShuffle,
                    onCycleRepeat = onCycleRepeat,
                    onOpenQueue = onOpenQueue,
                    onOpenLyrics = onOpenLyrics,
                    height = if (m.compact) 42.dp else 48.dp,
                )
            }
        }
    }
}
