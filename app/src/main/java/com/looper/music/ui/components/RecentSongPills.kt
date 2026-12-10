package com.looper.music.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.core.theme.AppFonts
import com.looper.music.core.theme.AppRadius
import com.looper.music.core.theme.AppSpacing
import com.looper.music.data.db.SongEntity
import com.looper.music.platform.TouchHaptics

@Composable
fun RecentSongPills(
    songs: List<SongEntity>,
    onSongClick: (SongEntity) -> Unit,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 16.dp,
    currentSongId: Long? = null,
    isPlaying: Boolean = false,
) {
    if (songs.isEmpty()) return
    val row1Songs = songs.filterIndexed { idx, _ -> idx % 2 == 0 }
    val row2Songs = songs.filterIndexed { idx, _ -> idx % 2 == 1 }
    val hasTwoRows = songs.size > 1

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(if (hasTwoRows) 100.dp else 50.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = horizontalPadding),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.s8)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    row1Songs.forEach { song ->
                        RecentSongPillItem(
                            song = song,
                            isCurrent = song.id == currentSongId,
                            isPlaying = isPlaying && song.id == currentSongId,
                            onClick = { onSongClick(song) },
                        )
                    }
                }
                if (hasTwoRows) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        row2Songs.forEach { song ->
                            RecentSongPillItem(
                                song = song,
                                isCurrent = song.id == currentSongId,
                                isPlaying = isPlaying && song.id == currentSongId,
                                onClick = { onSongClick(song) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentSongPillItem(
    song: SongEntity,
    isCurrent: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
) {
    val view = LocalView.current
    Box(modifier = Modifier.padding(end = AppSpacing.s8)) {
        PremiumSection(
            borderRadius = RoundedCornerShape(AppRadius.x6l),
            useCenter = false,
            onTap = {
                TouchHaptics.light(view)
                onClick()
            },
        ) {
            Row(
                modifier = Modifier
                    .widthIn(max = 240.dp)
                    .padding(horizontal = AppSpacing.s12, vertical = AppSpacing.s8),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SongArtwork(
                    artPath = song.artPath,
                    isCurrent = isCurrent,
                    isPlaying = isPlaying,
                    size = 24.dp,
                    borderRadius = RoundedCornerShape(AppRadius.xs),
                    indicatorSize = 16.dp,
                )
                Spacer(Modifier.width(AppSpacing.s6))
                Text(
                    text = song.title,
                    fontFamily = AppFonts.family(AppFonts.JOST),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
