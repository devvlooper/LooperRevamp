package com.looper.music.ui.player

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.core.defaults.PlayerStyle
import com.looper.music.data.db.SongEntity
import com.looper.music.playback.PlaybackUiState
import com.looper.music.playback.dsp.SpectrumFrame
import com.looper.music.ui.components.formatDuration
import com.looper.music.ui.shaders.DitheredPlayerGradientBackground
import com.looper.music.ui.shaders.GradientAudioEnergy
import com.looper.music.ui.shaders.PlayerBackgroundSwitcher

@Composable
fun StyledNowPlayingHost(
    style: PlayerStyle,
    state: PlaybackUiState,
    tertiaryColor: Color,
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
    onOpenSleepTimer: () -> Unit,
    artScale: Float = 1f,
    showLyrics: Boolean = false,
    lyricsFontScale: Float = 1f,
    lyricsSyncStyle: String = "word",
    visualizerType: ArtworkVisualizerType = ArtworkVisualizerType.NONE,
    spectrumFrame: SpectrumFrame = SpectrumFrame(),
    expandProgress: Float = 1f,
    onOpenLyricsMenu: () -> Unit = {},
    onOpenStylePicker: () -> Unit = {},
    onOpenGestureTips: () -> Unit = {},
    onOpenSongMenu: () -> Unit = {},
    onOpenQualityDetails: () -> Unit = {},
) {
    val song = state.currentSong ?: return
    val accent = MaterialTheme.colorScheme.primary
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    Box(modifier = Modifier.fillMaxSize()) {
        if (style != PlayerStyle.Immersive || isLandscape) {
            PlayerBackgroundSwitcher(targetKey = song.id) {
                DitheredPlayerGradientBackground(
                    primaryColor = accent,
                    secondaryColor = tertiaryColor,
                    darkness = 0.22f,
                    animate = state.isPlaying,
                    audioEnergy = GradientAudioEnergy.fromSpectrum(spectrumFrame),
                )
            }
        }

        if (isLandscape) {
            PlayerLandscapeLayout(
                style = style,
                song = song,
                state = state,
                accentColor = accent,
                artScale = artScale,
                visualizerType = visualizerType,
                spectrumFrame = spectrumFrame,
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
        } else {
            when (style) {
                PlayerStyle.Arc,
                PlayerStyle.Disc,
                PlayerStyle.Card,
                PlayerStyle.Capsule,
                PlayerStyle.Asymmetric,
                PlayerStyle.Fullbleed -> StyledPlayerLayout(
                    style = style,
                    song = song,
                    state = state,
                    accentColor = accent,
                    artScale = artScale,
                    visualizerType = visualizerType,
                    spectrumFrame = spectrumFrame,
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
                    onOpenGestureTips = onOpenGestureTips,
                    onOpenSongMenu = onOpenSongMenu,
                    onOpenQualityDetails = onOpenQualityDetails,
                )

                PlayerStyle.Immersive -> ImmersivePlayerLayout(
                    song = song,
                    state = state,
                    accentColor = accent,
                    tertiaryColor = tertiaryColor,
                    showLyrics = showLyrics,
                    lyricsFontScale = lyricsFontScale,
                    lyricsSyncStyle = lyricsSyncStyle,
                    visualizerType = visualizerType,
                    spectrumFrame = spectrumFrame,
                    expandProgress = expandProgress,
                    onPlayPause = onPlayPause,
                    onNext = onNext,
                    onPrevious = onPrevious,
                    onSeek = onSeek,
                    onToggleFavorite = onToggleFavorite,
                    onOpenLyrics = onOpenLyrics,
                    onOpenLyricsMenu = onOpenLyricsMenu,
                    onOpenQueue = onOpenQueue,
                    onOpenStylePicker = onOpenStylePicker,
                    onOpenSongMenu = onOpenSongMenu,
                )

                PlayerStyle.Linear,
                PlayerStyle.Vista -> StudioPlayerLayout(
                    style = style,
                    song = song,
                    state = state,
                    accentColor = accent,
                    visualizerType = visualizerType,
                    spectrumFrame = spectrumFrame,
                    onDismiss = onDismiss,
                    onPlayPause = onPlayPause,
                    onNext = onNext,
                    onPrevious = onPrevious,
                    onSeek = onSeek,
                    onToggleFavorite = onToggleFavorite,
                    onOpenLyrics = onOpenLyrics,
                    onOpenQueue = onOpenQueue,
                    onOpenStylePicker = onOpenStylePicker,
                    onOpenSongMenu = onOpenSongMenu,
                    onOpenQualityDetails = onOpenQualityDetails,
                )

                PlayerStyle.M3Wavy,
                PlayerStyle.M3Scallop,
                PlayerStyle.M3Clover,
                PlayerStyle.M3Burst -> ExpressivePlayerLayout(
                    style = style,
                    song = song,
                    state = state,
                    accentColor = accent,
                    artScale = artScale,
                    visualizerType = visualizerType,
                    spectrumFrame = spectrumFrame,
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

                PlayerStyle.Classic -> ClassicPlayerLayout(
                    song = song,
                    state = state,
                    accentColor = accent,
                    visualizerType = visualizerType,
                    spectrumFrame = spectrumFrame,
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
                    onOpenSleepTimer = onOpenSleepTimer,
                    onOpenStylePicker = onOpenStylePicker,
                    onOpenSongMenu = onOpenSongMenu,
                    onOpenQualityDetails = onOpenQualityDetails,
                )
            }
        }
    }
}

/**
 * Group D — `Classic` Portrait Layout (`411.43 x 891.43` reference).
 */
@Composable
private fun ClassicPlayerLayout(
    song: SongEntity,
    state: PlaybackUiState,
    accentColor: Color,
    visualizerType: ArtworkVisualizerType,
    spectrumFrame: SpectrumFrame,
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
    onOpenSleepTimer: () -> Unit,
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
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        val m = PlayerPortraitMetrics(maxWidth.value, maxHeight.value)
        Column(
            modifier = Modifier
                .widthIn(max = m.maxLayoutWidth)
                .fillMaxSize()
                .padding(bottom = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Close", tint = Color.White)
                }
                QualityBadge(song = song, onClick = onOpenQualityDetails)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SleepTimerClock(
                        remainingMs = state.sleepTimerRemainingMs ?: 0L,
                        totalMs = 30 * 60_000L,
                        accentColor = accentColor,
                        onClick = onOpenSleepTimer,
                    )
                    IconButton(onClick = onOpenSongMenu, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Rounded.MoreHoriz, contentDescription = "More", tint = Color.White)
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            ArtworkVisualizer(
                type = visualizerType,
                frame = spectrumFrame,
                artworkColor = accentColor,
                themeColor = accentColor,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = m.scaled(20f))
                    .aspectRatio(1f)
                    .shadow(16.dp, RoundedCornerShape(12.dp), clip = false),
            ) {
                GestureArtwork(
                    artworkPath = song.artworkPath,
                    title = song.title,
                    isPlaying = state.isPlaying,
                    hasPrevious = state.queue.size > 1,
                    hasNext = state.queue.size > 1,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxSize(),
                    onTap = onOpenLyrics,
                    onDoubleTapSeek = { delta -> onSeek((state.positionMs + delta).coerceIn(0L, duration)) },
                    onSwipeNext = onNext,
                    onSwipePrevious = onPrevious,
                    onLongPress = onOpenSongMenu,
                    onExtendedHold = onOpenStylePicker,
                )
            }

            Spacer(Modifier.weight(1f))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = song.title,
                        color = Color.White,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = song.artist ?: "Unknown Artist",
                        color = Color.White.copy(alpha = 0.60f),
                        fontSize = 16.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                FavoriteButtonWithGlow(
                    isFavorite = song.isFavorite,
                    onToggle = { onToggleFavorite(song) },
                )
            }

            Spacer(Modifier.height(14.dp))

            Column(modifier = Modifier.padding(horizontal = 28.dp)) {
                ExpressiveSlider(
                    value = fraction,
                    onValueChange = { f -> onSeek((f * duration).toLong()) },
                    isPlaying = state.isPlaying,
                    accentColor = accentColor,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(formatDuration(state.positionMs), color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp)
                    Text(formatDuration(duration), color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp)
                }
            }

            Spacer(Modifier.height(14.dp))

            // 80dp Transport Row (L 40 / R 12 caps, 12dp Play square, 6dp gaps)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(80.dp)
                    .padding(horizontal = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .clip(RoundedCornerShape(topStart = 40.dp, bottomStart = 40.dp, topEnd = 12.dp, bottomEnd = 12.dp))
                        .background(Color.White.copy(alpha = 0.10f))
                        .clickable(onClick = onPrevious),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", tint = Color.White, modifier = Modifier.size(32.dp))
                }
                Box(
                    modifier = Modifier
                        .weight(1.1f)
                        .fillMaxSize()
                        .clip(RoundedCornerShape(12.dp))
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
                        .weight(1f)
                        .fillMaxSize()
                        .clip(RoundedCornerShape(topStart = 12.dp, bottomStart = 12.dp, topEnd = 40.dp, bottomEnd = 40.dp))
                        .background(Color.White.copy(alpha = 0.10f))
                        .clickable(onClick = onNext),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.SkipNext, contentDescription = "Next", tint = Color.White, modifier = Modifier.size(32.dp))
                }
            }

            Spacer(Modifier.height(12.dp))

            SegmentedUtilityRow(
                shuffleEnabled = state.shuffleEnabled,
                repeatMode = state.repeatMode,
                accentColor = accentColor,
                onToggleShuffle = onToggleShuffle,
                onCycleRepeat = onCycleRepeat,
                onOpenQueue = onOpenQueue,
                onOpenLyrics = onOpenLyrics,
                height = 56.dp,
                gap = 6.dp,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
        }
    }
}
