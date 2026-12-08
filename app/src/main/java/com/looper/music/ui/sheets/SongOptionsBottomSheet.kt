package com.looper.music.ui.sheets

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.NotInterested
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.looper.music.core.theme.AppColors
import com.looper.music.core.theme.AppRadius
import com.looper.music.core.theme.AppSpacing
import com.looper.music.data.db.SongEntity
import com.looper.music.ui.components.ArtworkBox

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongOptionsBottomSheet(
    song: SongEntity,
    isFavorite: Boolean,
    isOnline: Boolean = false,
    coverSourceLabel: String = "Embedded",
    animatedSourceLabel: String? = null,
    showRemoveFromPlaylist: Boolean = false,
    onShowDetails: () -> Unit,
    onAddToPlaylists: () -> Unit,
    onDownloadOrPlayNext: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onShare: () -> Unit,
    onOpenPlayerStyle: (() -> Unit)? = null,
    onRemoveFromPlaylist: (() -> Unit)? = null,
    onOpenTechnicalInfo: () -> Unit,
    onNotInterested: (() -> Unit)? = null,
    onBlockArtist: (() -> Unit)? = null,
    onEditSong: () -> Unit,
    onDeleteSong: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)

    AppBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AppSpacing.s16, vertical = AppSpacing.s8),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.s12),
        ) {
            // Track Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.s12),
            ) {
                ArtworkBox(
                    artPath = song.artPath,
                    contentDescription = song.title,
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(AppRadius.r12)),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        song.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        song.artist ?: "Unknown Artist",
                        style = MaterialTheme.typography.bodySmall,
                        color = AppColors.textSub,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = onShowDetails) {
                    Icon(Icons.Rounded.Info, contentDescription = "Song Details", tint = AppColors.textSub)
                }
            }

            // Quick-Action Grid
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.s8),
            ) {
                QuickActionTile(
                    icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                    label = "Playlists",
                    onClick = onAddToPlaylists,
                    modifier = Modifier.weight(1f),
                )
                QuickActionTile(
                    icon = if (isOnline) Icons.Rounded.Download else Icons.Rounded.PlaylistPlay,
                    label = if (isOnline) "Download" else "Play Next",
                    onClick = onDownloadOrPlayNext,
                    modifier = Modifier.weight(1f),
                )
                QuickActionTile(
                    icon = Icons.Rounded.Equalizer,
                    label = "Equalizer",
                    onClick = onOpenEqualizer,
                    modifier = Modifier.weight(1f),
                )
            }

            // Artwork Source Card
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(AppRadius.r14),
                color = AppColors.glassTile,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppSpacing.s14, vertical = AppSpacing.s10),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Cover: $coverSourceLabel", style = MaterialTheme.typography.labelMedium, color = AppColors.textSub)
                    if (!animatedSourceLabel.isNullOrBlank()) {
                        Text(
                            "Motion: $animatedSourceLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

            OptionRow(Icons.Rounded.PlaylistPlay, "Play next", onClick = onPlayNext)
            OptionRow(Icons.AutoMirrored.Rounded.QueueMusic, "Add to queue", onClick = onAddToQueue)
            OptionRow(
                icon = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                label = if (isFavorite) "Remove from Favorites" else "Add to Favorites",
                onClick = onToggleFavorite,
            )
            OptionRow(Icons.Rounded.Bedtime, "Sleep Timer", onClick = onOpenSleepTimer)
            OptionRow(Icons.Rounded.Share, "Share", onClick = onShare)
            if (onOpenPlayerStyle != null) {
                OptionRow(Icons.Rounded.Style, "Player Style", onClick = onOpenPlayerStyle)
            }
            if (showRemoveFromPlaylist && onRemoveFromPlaylist != null) {
                OptionRow(Icons.Rounded.DeleteOutline, "Remove from playlist", onClick = onRemoveFromPlaylist)
            }
            OptionRow(Icons.Rounded.GraphicEq, "Technical Info & Frequency", onClick = onOpenTechnicalInfo)

            if (isOnline) {
                if (onNotInterested != null) {
                    OptionRow(Icons.Rounded.NotInterested, "Not Interested", onClick = onNotInterested)
                }
                if (onBlockArtist != null) {
                    OptionRow(Icons.Rounded.Block, "Block Artist", onClick = onBlockArtist)
                }
            }

            // Bottom split CTA: Edit Song Info (flex 234) + Delete (flex 115)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = AppSpacing.s6, bottom = AppSpacing.s12),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.s10),
            ) {
                OutlinedButton(
                    onClick = onEditSong,
                    modifier = Modifier.weight(234f),
                    shape = RoundedCornerShape(AppRadius.r14),
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("Edit Song Info")
                }
                OutlinedButton(
                    onClick = onDeleteSong,
                    modifier = Modifier.weight(115f),
                    shape = RoundedCornerShape(AppRadius.r14),
                    border = BorderStroke(1.dp, Color(0xFFFF6B8B).copy(alpha = 0.65f)),
                ) {
                    Text("Delete", color = Color(0xFFFF6B8B))
                }
            }
        }
    }
}

@Composable
private fun QuickActionTile(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(AppRadius.r14))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(AppRadius.r14),
        color = AppColors.glassTile,
    ) {
        Column(
            modifier = Modifier.padding(vertical = AppSpacing.s12),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(icon, contentDescription = label, tint = Color.White)
            Text(label, style = MaterialTheme.typography.labelSmall, color = AppColors.textSub, maxLines = 1)
        }
    }
}

@Composable
private fun OptionRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AppRadius.r12))
            .clickable(onClick = onClick)
            .padding(horizontal = AppSpacing.s8, vertical = AppSpacing.s10),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.s12),
    ) {
        Icon(icon, contentDescription = label, tint = AppColors.textSub, modifier = Modifier.size(20.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, color = Color.White)
    }
}
