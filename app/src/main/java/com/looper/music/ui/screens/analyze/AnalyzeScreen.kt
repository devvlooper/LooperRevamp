package com.looper.music.ui.screens.analyze

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.core.theme.AppFonts
import com.looper.music.core.theme.AppRadius
import com.looper.music.core.theme.AppSpacing
import com.looper.music.data.db.SongEntity
import com.looper.music.features.analyze.AnalyzeSnapshot

@Composable
fun AnalyzeScreen(
    snapshot: AnalyzeSnapshot,
    onBack: () -> Unit,
    onPlaySong: (SongEntity) -> Unit,
    onPlayTopSongs: (List<SongEntity>) -> Unit = { songs -> songs.firstOrNull()?.let(onPlaySong) },
    onOpenArtist: (String) -> Unit = {},
    onOpenAlbum: (String) -> Unit = {},
) {
    var showTop20 by remember { mutableStateOf(false) }
    val assets = LocalContext.current.assets
    val accent = MaterialTheme.colorScheme.primary

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        // Header matching _Header in looper_analyze_view.dart
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = AppSpacing.s16,
                    top = AppSpacing.s16,
                    end = AppSpacing.s16,
                    bottom = AppSpacing.s12,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                onClick = onBack,
                modifier = Modifier.size(48.dp),
                shape = RoundedCornerShape(AppRadius.xxxl),
                color = Color.White.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f)),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Spacer(Modifier.width(AppSpacing.s14))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Looper Analyze",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = AppFonts.familyStyle(
                        assets = assets,
                        familyName = AppFonts.JOST,
                        weightDelta = 0,
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.5).sp,
                    ),
                )
                if (snapshot.hasHistory) {
                    Text(
                        text = "${snapshot.totalPlays} plays · ${snapshot.uniqueSongsPlayed} songs",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = AppFonts.familyStyle(
                            assets = assets,
                            familyName = AppFonts.JOST,
                            weightDelta = 0,
                            color = Color.White.copy(alpha = 0.5f),
                            fontSize = 12.sp,
                            letterSpacing = 0.sp,
                        ),
                    )
                }
            }
        }

        if (!snapshot.hasHistory) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(AppSpacing.s24),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    shape = RoundedCornerShape(AppRadius.r16),
                    color = Color.White.copy(alpha = 0.055f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                ) {
                    Column(
                        modifier = Modifier.padding(AppSpacing.s24),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .background(accent.copy(alpha = 0.15f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.BarChart,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(26.dp),
                            )
                        }
                        Spacer(Modifier.height(AppSpacing.s14))
                        Text(
                            text = "No listening history yet",
                            style = AppFonts.familyStyle(
                                assets = assets,
                                familyName = AppFonts.JOST,
                                weightDelta = 0,
                                color = Color.White,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(AppSpacing.s6))
                        Text(
                            text = "Start listening to songs to unlock your personal Looper Analyze insights.",
                            style = AppFonts.familyStyle(
                                assets = assets,
                                familyName = AppFonts.JOST,
                                weightDelta = 0,
                                color = Color.White.copy(alpha = 0.55f),
                                fontSize = 13.sp,
                            ),
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        } else {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val isTwoColumn = maxWidth >= 720.dp

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = AppSpacing.s16,
                        top = AppSpacing.s4,
                        end = AppSpacing.s16,
                        bottom = 160.dp,
                    ),
                ) {
                    if (isTwoColumn) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(AppSpacing.s20),
                                verticalAlignment = Alignment.Top,
                            ) {
                                // Lead column: Hero, Overview, Highlights, TopSongs
                                Column(modifier = Modifier.weight(1f)) {
                                    var idx = 0
                                    snapshot.topSongs.firstOrNull()?.let { top ->
                                        Box(modifier = Modifier.padding(bottom = 26.dp)) {
                                            StaggeredReveal(idx++) {
                                                AnalyzeHeroCard(
                                                    topSong = top,
                                                    onPlayTopSongs = { onPlayTopSongs(snapshot.topSongs.map { it.song }) },
                                                )
                                            }
                                        }
                                    }
                                    Box(modifier = Modifier.padding(bottom = 26.dp)) {
                                        StaggeredReveal(idx++) { AnalyzeOverview(snapshot) }
                                    }
                                    Box(modifier = Modifier.padding(bottom = 26.dp)) {
                                        StaggeredReveal(idx++) { AnalyzeHighlights(snapshot) }
                                    }
                                    if (snapshot.topSongs.isNotEmpty()) {
                                        Box(modifier = Modifier.padding(bottom = 26.dp)) {
                                            StaggeredReveal(idx) {
                                                AnalyzeTopSongsSection(
                                                    topSongs = snapshot.topSongs,
                                                    showTop20 = showTop20,
                                                    onToggleLimit = { showTop20 = it },
                                                    onPlaySong = onPlaySong,
                                                )
                                            }
                                        }
                                    }
                                }

                                // Rest column: TopArtists, TrendChart, GenreDonut, TopAlbums, ActivityHeatmap
                                Column(modifier = Modifier.weight(1f)) {
                                    var idx = 1
                                    if (snapshot.topArtists.isNotEmpty()) {
                                        Box(modifier = Modifier.padding(bottom = 26.dp)) {
                                            StaggeredReveal(idx++) {
                                                AnalyzeTopArtistsSection(snapshot.topArtists, onOpenArtist)
                                            }
                                        }
                                    }
                                    Box(modifier = Modifier.padding(bottom = 26.dp)) {
                                        StaggeredReveal(idx++) {
                                            AnalyzeTrendChart(snapshot.dailyCounts30d)
                                        }
                                    }
                                    if (snapshot.genreBreakdown.isNotEmpty()) {
                                        Box(modifier = Modifier.padding(bottom = 26.dp)) {
                                            StaggeredReveal(idx++) {
                                                AnalyzeGenreDonut(snapshot.genreBreakdown)
                                            }
                                        }
                                    }
                                    if (snapshot.topAlbums.isNotEmpty()) {
                                        Box(modifier = Modifier.padding(bottom = 26.dp)) {
                                            StaggeredReveal(idx++) {
                                                AnalyzeTopAlbumsSection(snapshot.topAlbums, onOpenAlbum)
                                            }
                                        }
                                    }
                                    Box(modifier = Modifier.padding(bottom = 26.dp)) {
                                        StaggeredReveal(idx) {
                                            AnalyzeActivityHeatmap(snapshot.activityHeatmap, snapshot.peakSlot)
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        var idx = 0
                        snapshot.topSongs.firstOrNull()?.let { top ->
                            val revealIdx = idx++
                            item {
                                Box(modifier = Modifier.padding(bottom = 26.dp)) {
                                    StaggeredReveal(revealIdx) {
                                        AnalyzeHeroCard(
                                            topSong = top,
                                            onPlayTopSongs = { onPlayTopSongs(snapshot.topSongs.map { it.song }) },
                                        )
                                    }
                                }
                            }
                        }
                        val overviewIdx = idx++
                        item {
                            Box(modifier = Modifier.padding(bottom = 26.dp)) {
                                StaggeredReveal(overviewIdx) { AnalyzeOverview(snapshot) }
                            }
                        }
                        val highlightsIdx = idx++
                        item {
                            Box(modifier = Modifier.padding(bottom = 26.dp)) {
                                StaggeredReveal(highlightsIdx) { AnalyzeHighlights(snapshot) }
                            }
                        }
                        if (snapshot.topSongs.isNotEmpty()) {
                            val topSongsIdx = idx++
                            item {
                                Box(modifier = Modifier.padding(bottom = 26.dp)) {
                                    StaggeredReveal(topSongsIdx) {
                                        AnalyzeTopSongsSection(
                                            topSongs = snapshot.topSongs,
                                            showTop20 = showTop20,
                                            onToggleLimit = { showTop20 = it },
                                            onPlaySong = onPlaySong,
                                        )
                                    }
                                }
                            }
                        }
                        if (snapshot.topArtists.isNotEmpty()) {
                            val artistsIdx = idx++
                            item {
                                Box(modifier = Modifier.padding(bottom = 26.dp)) {
                                    StaggeredReveal(artistsIdx) {
                                        AnalyzeTopArtistsSection(snapshot.topArtists, onOpenArtist)
                                    }
                                }
                            }
                        }
                        val trendIdx = idx++
                        item {
                            Box(modifier = Modifier.padding(bottom = 26.dp)) {
                                StaggeredReveal(trendIdx) { AnalyzeTrendChart(snapshot.dailyCounts30d) }
                            }
                        }
                        if (snapshot.genreBreakdown.isNotEmpty()) {
                            val genreIdx = idx++
                            item {
                                Box(modifier = Modifier.padding(bottom = 26.dp)) {
                                    StaggeredReveal(genreIdx) { AnalyzeGenreDonut(snapshot.genreBreakdown) }
                                }
                            }
                        }
                        if (snapshot.topAlbums.isNotEmpty()) {
                            val albumsIdx = idx++
                            item {
                                Box(modifier = Modifier.padding(bottom = 26.dp)) {
                                    StaggeredReveal(albumsIdx) {
                                        AnalyzeTopAlbumsSection(snapshot.topAlbums, onOpenAlbum)
                                    }
                                }
                            }
                        }
                        val heatmapIdx = idx
                        item {
                            Box(modifier = Modifier.padding(bottom = 26.dp)) {
                                StaggeredReveal(heatmapIdx) {
                                    AnalyzeActivityHeatmap(snapshot.activityHeatmap, snapshot.peakSlot)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
