package com.looper.music.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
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
import androidx.compose.ui.unit.dp
import com.looper.music.core.theme.AppColors
import com.looper.music.core.theme.AppRadius
import com.looper.music.core.theme.AppSpacing
import com.looper.music.data.db.SongEntity
import com.looper.music.features.analyze.AnalyzeSnapshot
import com.looper.music.features.analyze.DayPart
import com.looper.music.ui.components.ArtworkBox

/**
 * 1:1 port of `AnalyzeTopSongsLimit` (`analyze_notifier.dart`).
 */
object AnalyzeTopSongsLimit {
    const val DEFAULT = 10
    const val EXPANDED = 20
}

/**
 * 1:1 port of `LooperAnalyzeView` (`looper_analyze_view.dart`).
 */
@Composable
fun LooperAnalyzeView(
    snapshot: AnalyzeSnapshot,
    onBack: () -> Unit,
    onPlaySong: (SongEntity) -> Unit,
) {
    AnalyzeScreen(
        snapshot = snapshot,
        onBack = onBack,
        onPlaySong = onPlaySong,
    )
}

@Composable
fun AnalyzeScreen(
    snapshot: AnalyzeSnapshot,
    onBack: () -> Unit,
    onPlaySong: (SongEntity) -> Unit,
) {
    val accent = MaterialTheme.colorScheme.primary
    val totalMins = snapshot.totalListenedMs / 60_000L

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = AppSpacing.s32),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.s16),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(AppSpacing.s12),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
                Text("Looper Analyze", style = MaterialTheme.typography.headlineSmall, color = Color.White)
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.s16),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.s10),
            ) {
                MetricBox("Listened", "${totalMins}m", Modifier.weight(1f))
                MetricBox("Total Plays", "${snapshot.totalPlays}", Modifier.weight(1f))
                MetricBox("Streak", "${snapshot.streaks.currentDays}d (max ${snapshot.streaks.longestDays}d)", Modifier.weight(1f))
            }
        }

        item {
            Surface(
                modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.s16),
                shape = RoundedCornerShape(AppRadius.card),
                color = AppColors.Grey14,
            ) {
                Column(modifier = Modifier.padding(AppSpacing.s16), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Library Explored (${(snapshot.libraryExploredFraction * 100).toInt()}%)",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                    )
                    LinearProgressIndicator(
                        progress = { snapshot.libraryExploredFraction },
                        modifier = Modifier.fillMaxWidth().height(6.dp),
                        color = accent,
                    )
                    snapshot.peakSlot?.let { peak ->
                        val days = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
                        Text(
                            "Peak time: ${days[peak.weekdayIndex]} ${peak.part.label} (${peak.plays} plays)",
                            style = MaterialTheme.typography.bodySmall,
                            color = AppColors.White72,
                        )
                    }
                }
            }
        }

        // 30-Day Trend Bars
        item {
            val maxPlays = snapshot.dailyCounts30d.maxOfOrNull { it.plays }?.coerceAtLeast(1) ?: 1
            Surface(
                modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.s16),
                shape = RoundedCornerShape(AppRadius.card),
                color = AppColors.Grey14,
            ) {
                Column(modifier = Modifier.padding(AppSpacing.s16)) {
                    Text("30-Day Listening Trend", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().height(84.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        for (pt in snapshot.dailyCounts30d) {
                            val hFrac = (pt.plays.toFloat() / maxPlays).coerceAtLeast(0.05f)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height((80f * hFrac).dp)
                                    .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                                    .background(if (pt.plays > 0) accent else AppColors.Grey26),
                            )
                        }
                    }
                }
            }
        }

        // 7 x 4 Activity Heatmap
        item {
            val maxCell = snapshot.activityHeatmap.maxOfOrNull { it.plays }?.coerceAtLeast(1) ?: 1
            Surface(
                modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.s16),
                shape = RoundedCornerShape(AppRadius.card),
                color = AppColors.Grey14,
            ) {
                Column(modifier = Modifier.padding(AppSpacing.s16), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Activity Pattern", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    for (part in DayPart.entries) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(part.label, style = MaterialTheme.typography.labelSmall, color = AppColors.White72, modifier = Modifier.width(66.dp))
                            for (wd in 0..6) {
                                val cell = snapshot.activityHeatmap.firstOrNull { it.weekdayIndex == wd && it.part == part }
                                val alpha = ((cell?.plays ?: 0).toFloat() / maxCell).coerceIn(0.08f, 1f)
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(20.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(accent.copy(alpha = alpha)),
                                )
                            }
                        }
                    }
                }
            }
        }

        if (snapshot.topArtists.isNotEmpty()) {
            item {
                Text("Top Artists", style = MaterialTheme.typography.titleLarge, color = Color.White, modifier = Modifier.padding(horizontal = AppSpacing.s16))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = AppSpacing.s16),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.s12),
                ) {
                    items(snapshot.topArtists) { artist ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(92.dp)) {
                            ArtworkBox(artist.artPath, artist.name, 78.dp, cornerRadius = AppRadius.pill)
                            Spacer(Modifier.height(4.dp))
                            Text(artist.name, color = Color.White, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                            Text("${artist.totalPlays} plays", color = AppColors.White50, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }

        if (snapshot.topSongs.isNotEmpty()) {
            item {
                Text("Top Tracks", style = MaterialTheme.typography.titleLarge, color = Color.White, modifier = Modifier.padding(horizontal = AppSpacing.s16))
            }
            items(snapshot.topSongs.take(20)) { stat ->
                Surface(
                    onClick = { onPlaySong(stat.song) },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.s16),
                    shape = RoundedCornerShape(AppRadius.tile),
                    color = AppColors.Grey14,
                ) {
                    Row(modifier = Modifier.padding(AppSpacing.s12), verticalAlignment = Alignment.CenterVertically) {
                        ArtworkBox(stat.song.artPath, stat.song.title, 44.dp, cornerRadius = AppRadius.md)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stat.song.title, color = Color.White, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                            Text("${stat.song.playCount} plays", color = AppColors.White72, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricBox(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(AppRadius.card),
        color = AppColors.Grey14,
    ) {
        Column(modifier = Modifier.padding(AppSpacing.s12)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = AppColors.White50)
            Text(value, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        }
    }
}
