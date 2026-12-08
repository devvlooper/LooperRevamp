package com.looper.music.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.looper.music.core.defaults.LyricsStyle
import com.looper.music.core.defaults.PlayerStyle
import com.looper.music.core.theme.AppColors
import com.looper.music.core.theme.AppSpacing
import com.looper.music.data.db.SongEntity
import com.looper.music.playback.PlaybackUiState
import com.looper.music.playback.dsp.SpectrumFrame
import com.looper.music.ui.components.SongRow
import com.looper.music.ui.lyrics.StyledLyricsScreen
import com.looper.music.ui.player.ArtworkVisualizerType
import com.looper.music.ui.player.GesturesTutorialSheet
import com.looper.music.ui.player.LikeCelebrationSlot
import com.looper.music.ui.player.NowPlayingSongSheet
import com.looper.music.ui.player.PlayerStylePickerScreen
import com.looper.music.ui.player.QualityDetailsSheet
import com.looper.music.ui.player.SleepTimerSheet
import com.looper.music.ui.player.StyledNowPlayingHost

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingScreen(
    state: PlaybackUiState,
    playerStyle: PlayerStyle,
    lyricsStyle: LyricsStyle,
    tertiaryColor: Color,
    onDismiss: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleFavorite: (SongEntity) -> Unit,
    onSelectQueueSong: (SongEntity) -> Unit,
    onSetSleepTimer: (Int) -> Unit,
    visualizerType: ArtworkVisualizerType = ArtworkVisualizerType.NONE,
    spectrumFrame: SpectrumFrame = SpectrumFrame(),
    onSelectPlayerStyle: ((PlayerStyle) -> Unit)? = null,
) {
    val song = state.currentSong ?: return
    val accent = MaterialTheme.colorScheme.primary

    var activeStyle by remember(playerStyle) { mutableStateOf(playerStyle) }
    var showLyrics by remember { mutableStateOf(false) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var showSleepSheet by remember { mutableStateOf(false) }
    var showSongSheet by remember { mutableStateOf(false) }
    var showStylePicker by remember { mutableStateOf(false) }
    var showGestureTips by remember { mutableStateOf(false) }
    var showQualitySheet by remember { mutableStateOf(false) }
    var celebrationTrigger by remember { mutableIntStateOf(0) }
    var celebrationIsLike by remember { mutableStateOf(true) }

    Box(modifier = Modifier.fillMaxSize()) {
        StyledNowPlayingHost(
            style = activeStyle,
            state = state,
            tertiaryColor = tertiaryColor,
            onDismiss = onDismiss,
            onPlayPause = onPlayPause,
            onNext = onNext,
            onPrevious = onPrevious,
            onSeek = onSeek,
            onToggleShuffle = onToggleShuffle,
            onCycleRepeat = onCycleRepeat,
            onToggleFavorite = { target ->
                celebrationIsLike = !target.isFavorite
                celebrationTrigger++
                onToggleFavorite(target)
            },
            onOpenLyrics = { showLyrics = true },
            onOpenQueue = { showQueueSheet = true },
            onOpenSleepTimer = { showSleepSheet = true },
            visualizerType = visualizerType,
            spectrumFrame = spectrumFrame,
            onOpenStylePicker = { showStylePicker = true },
            onOpenGestureTips = { showGestureTips = true },
            onOpenSongMenu = { showSongSheet = true },
            onOpenQualityDetails = { showQualitySheet = true },
        )

        LikeCelebrationSlot(
            triggerId = celebrationTrigger,
            isLike = celebrationIsLike,
            accentColor = accent,
        )

        if (showStylePicker) {
            PlayerStylePickerScreen(
                currentStyle = activeStyle,
                song = song,
                accentColor = accent,
                onSelectStyle = { picked ->
                    activeStyle = picked
                    onSelectPlayerStyle?.invoke(picked)
                },
                onDismiss = { showStylePicker = false },
            )
        }
    }

    if (showSleepSheet) {
        SleepTimerSheet(
            remainingMs = state.sleepTimerRemainingMs ?: 0L,
            accentColor = accent,
            onSetMinutes = onSetSleepTimer,
            onDismiss = { showSleepSheet = false },
        )
    }

    if (showSongSheet) {
        NowPlayingSongSheet(
            song = song,
            onToggleFavorite = { onToggleFavorite(song) },
            onOpenLyrics = { showLyrics = true },
            onOpenQueue = { showQueueSheet = true },
            onOpenSleepTimer = { showSleepSheet = true },
            onOpenStylePicker = { showStylePicker = true },
            onOpenQualityDetails = { showQualitySheet = true },
            onDismiss = { showSongSheet = false },
        )
    }

    if (showGestureTips) {
        GesturesTutorialSheet(onDismiss = { showGestureTips = false })
    }

    if (showQualitySheet) {
        QualityDetailsSheet(
            song = song,
            accentColor = accent,
            onDismiss = { showQualitySheet = false },
        )
    }

    if (showQueueSheet) {
        ModalBottomSheet(
            onDismissRequest = { showQueueSheet = false },
            containerColor = AppColors.Grey14,
        ) {
            Text(
                text = "Up Next (${state.queue.size})",
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
                modifier = Modifier.padding(horizontal = AppSpacing.s16, vertical = AppSpacing.s8),
            )
            LazyColumn(modifier = Modifier.fillMaxWidth().height(420.dp)) {
                itemsIndexed(state.queue, key = { idx, s -> "${idx}_${s.id}" }) { _, item ->
                    SongRow(
                        song = item,
                        isCurrent = item.id == song.id,
                        onClick = {
                            onSelectQueueSong(item)
                            showQueueSheet = false
                        },
                        onFavoriteClick = { onToggleFavorite(item) },
                    )
                }
            }
        }
    }

    if (showLyrics) {
        StyledLyricsScreen(
            style = lyricsStyle,
            state = state,
            tertiaryColor = tertiaryColor,
            onDismiss = { showLyrics = false },
            onPlayPause = onPlayPause,
            onNext = onNext,
            onPrevious = onPrevious,
            onSeek = onSeek,
        )
    }
}
