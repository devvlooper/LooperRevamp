package com.looper.music.ui.player

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.data.db.SongEntity
import com.looper.music.ui.components.ArtworkBox
import com.looper.music.ui.sheets.AppMenuActionRow
import com.looper.music.ui.sheets.AppMenuCard
import com.looper.music.ui.sheets.AppMenuDivider
import com.looper.music.ui.sheets.AppMenuSheet
import com.looper.music.ui.sheets.AppMenuTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingSongSheet(
    song: SongEntity,
    onToggleFavorite: () -> Unit,
    onOpenLyrics: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenStylePicker: () -> Unit,
    onOpenQualityDetails: () -> Unit,
    onDismiss: () -> Unit,
) {
    AppMenuSheet(onDismissRequest = onDismiss) {
        AppMenuCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ArtworkBox(
                    artPath = song.artworkPath,
                    contentDescription = song.title,
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(10.dp)),
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = song.title,
                        color = AppMenuTheme.PrimaryText,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = song.artist ?: "Unknown Artist",
                        color = AppMenuTheme.SecondaryText,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        AppMenuDivider()

        AppMenuActionRow(
            icon = if (song.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            title = if (song.isFavorite) "Remove from Favorites" else "Add to Favorites",
            onClick = {
                onToggleFavorite()
                onDismiss()
            },
        )
        AppMenuActionRow(
            icon = Icons.Rounded.Lyrics,
            title = "Lyrics",
            onClick = {
                onDismiss()
                onOpenLyrics()
            },
        )
        AppMenuActionRow(
            icon = Icons.Rounded.QueueMusic,
            title = "Up Next Queue",
            onClick = {
                onDismiss()
                onOpenQueue()
            },
        )
        AppMenuActionRow(
            icon = Icons.Rounded.Bedtime,
            title = "Sleep Timer",
            onClick = {
                onDismiss()
                onOpenSleepTimer()
            },
        )
        AppMenuActionRow(
            icon = Icons.Rounded.Palette,
            title = "Player Style",
            onClick = {
                onDismiss()
                onOpenStylePicker()
            },
        )
        AppMenuActionRow(
            icon = Icons.Rounded.Info,
            title = "Audio Quality Details",
            onClick = {
                onDismiss()
                onOpenQualityDetails()
            },
        )
    }
}
