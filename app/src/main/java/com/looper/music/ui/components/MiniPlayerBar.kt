package com.looper.music.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.looper.music.core.theme.AppColors
import com.looper.music.core.theme.AppIcons
import com.looper.music.core.theme.AppRadius
import com.looper.music.core.theme.AppSpacing
import com.looper.music.core.theme.LooperAssetIcon
import com.looper.music.playback.PlaybackUiState

object FluidSideSwipeRecognizer
class PremiumMusicBarState

@Composable
fun PremiumMusicBar(
    state: PlaybackUiState,
    onOpenNowPlaying: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    MiniPlayerBar(
        state = state,
        onOpenNowPlaying = onOpenNowPlaying,
        onPlayPause = onPlayPause,
        onNext = onNext,
        modifier = modifier,
    )
}

@Composable
fun MiniPlayerBar(
    state: PlaybackUiState,
    onOpenNowPlaying: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val song = state.currentSong ?: return
    val progress = if (state.durationMs > 0L) {
        (state.positionMs.toFloat() / state.durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.s12)
            .clip(RoundedCornerShape(AppRadius.pill))
            .clickable(onClick = onOpenNowPlaying),
        shape = RoundedCornerShape(AppRadius.pill),
        color = AppColors.Grey1A.copy(alpha = 0.94f),
        tonalElevation = 6.dp,
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.s10, vertical = AppSpacing.s8),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ArtworkBox(
                    artPath = song.artPath,
                    contentDescription = song.title,
                    size = 44.dp,
                    cornerRadius = AppRadius.pill,
                )
                Spacer(Modifier.width(AppSpacing.s12))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = song.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = song.artist ?: "Unknown Artist",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(
                    onClick = onPlayPause,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                ) {
                    LooperAssetIcon(
                        assetPath = if (state.isPlaying) AppIcons.pause else AppIcons.play,
                        contentDescription = "Play/Pause",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        size = AppIcons.miniPlayerIcon,
                    )
                }
                IconButton(onClick = onNext) {
                    LooperAssetIcon(
                        assetPath = AppIcons.miniNext,
                        contentDescription = "Next",
                        tint = Color.White,
                        size = AppIcons.miniPlayerIcon,
                    )
                }
            }
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .padding(horizontal = AppSpacing.s24),
                color = MaterialTheme.colorScheme.primary,
                trackColor = Color.Transparent,
            )
        }
    }
}
