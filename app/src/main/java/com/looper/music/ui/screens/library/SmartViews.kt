package com.looper.music.ui.screens.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.R
import com.looper.music.core.theme.AppFonts
import com.looper.music.core.theme.AppSpacing
import com.looper.music.data.db.SongEntity
import com.looper.music.platform.TouchHaptics
import com.looper.music.ui.components.EmptyStateCard
import com.looper.music.ui.components.FilterPill
import com.looper.music.ui.components.LibrarySourceFilter
import com.looper.music.ui.components.SongRow
import kotlin.math.ceil

/**
 * Compatibility wrapper for callers like `LooperApp.kt` that invoke `SmartSongsView`.
 */
@Composable
fun SmartSongsView(
    title: String,
    songs: List<SongEntity>,
    currentSongId: Long?,
    isPlaying: Boolean,
    onSongClick: (SongEntity) -> Unit,
    onFavoriteClick: (SongEntity) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (title) {
        "Favorites" -> FavoritesView(
            songs = songs,
            currentSongId = currentSongId,
            isPlaying = isPlaying,
            onSongClick = onSongClick,
            onFavoriteClick = onFavoriteClick,
            onBack = onBack,
            modifier = modifier,
        )
        "Recently Played", "History" -> RecentlyPlayedView(
            songs = songs,
            currentSongId = currentSongId,
            isPlaying = isPlaying,
            onSongClick = onSongClick,
            onFavoriteClick = onFavoriteClick,
            onBack = onBack,
            modifier = modifier,
        )
        "Downloads" -> DownloadsView(
            songs = songs,
            currentSongId = currentSongId,
            isPlaying = isPlaying,
            onSongClick = onSongClick,
            onFavoriteClick = onFavoriteClick,
            onBack = onBack,
            modifier = modifier,
        )
        else -> PagedSongsView(
            wrapperTitle = title,
            emptyIcon = Icons.Rounded.History,
            emptyTitle = stringResource(R.string.noSongsFound),
            songs = songs,
            currentSongId = currentSongId,
            isPlaying = isPlaying,
            showSourceFilter = true,
            isPaged = false,
            onSongClick = onSongClick,
            onFavoriteClick = onFavoriteClick,
            onBack = onBack,
            onOpenAccount = {},
            modifier = modifier,
        )
    }
}

/**
 * 1:1 port of `FavoritesView` (`lib/features/library/presentation/screens/smart_views.dart`).
 */
@Composable
fun FavoritesView(
    songs: List<SongEntity>,
    currentSongId: Long?,
    isPlaying: Boolean,
    onSongClick: (SongEntity) -> Unit,
    onFavoriteClick: (SongEntity) -> Unit,
    onBack: () -> Unit,
    onOpenAccount: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    PagedSongsView(
        wrapperTitle = "Favorites",
        emptyIcon = Icons.Rounded.FavoriteBorder,
        emptyTitle = stringResource(R.string.noFavoritesYet),
        songs = songs,
        currentSongId = currentSongId,
        isPlaying = isPlaying,
        showSourceFilter = true,
        isPaged = true,
        onSongClick = onSongClick,
        onFavoriteClick = onFavoriteClick,
        onBack = onBack,
        onOpenAccount = onOpenAccount,
        modifier = modifier,
    )
}

/**
 * 1:1 port of `RecentlyPlayedView` (`lib/features/library/presentation/screens/smart_views.dart`).
 */
@Composable
fun RecentlyPlayedView(
    songs: List<SongEntity>,
    currentSongId: Long?,
    isPlaying: Boolean,
    onSongClick: (SongEntity) -> Unit,
    onFavoriteClick: (SongEntity) -> Unit,
    onBack: () -> Unit,
    onOpenAccount: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    PagedSongsView(
        wrapperTitle = "Recently Played",
        emptyIcon = Icons.Rounded.History,
        emptyTitle = stringResource(R.string.noHistoryYet),
        songs = songs,
        currentSongId = currentSongId,
        isPlaying = isPlaying,
        showSourceFilter = true,
        isPaged = true,
        onSongClick = onSongClick,
        onFavoriteClick = onFavoriteClick,
        onBack = onBack,
        onOpenAccount = onOpenAccount,
        modifier = modifier,
    )
}

/**
 * 1:1 port of `DownloadsView` (`lib/features/library/presentation/screens/smart_views.dart`).
 */
@Composable
fun DownloadsView(
    songs: List<SongEntity>,
    currentSongId: Long?,
    isPlaying: Boolean,
    onSongClick: (SongEntity) -> Unit,
    onFavoriteClick: (SongEntity) -> Unit,
    onBack: () -> Unit,
    onOpenAccount: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    PagedSongsView(
        wrapperTitle = "Downloads",
        emptyIcon = Icons.Rounded.Download,
        emptyTitle = stringResource(R.string.noSongsFound),
        songs = songs,
        currentSongId = currentSongId,
        isPlaying = isPlaying,
        showSourceFilter = false,
        isPaged = false,
        onSongClick = onSongClick,
        onFavoriteClick = onFavoriteClick,
        onBack = onBack,
        onOpenAccount = onOpenAccount,
        modifier = modifier,
    )
}

@Composable
private fun PagedSongsView(
    wrapperTitle: String,
    emptyIcon: ImageVector,
    emptyTitle: String,
    songs: List<SongEntity>,
    currentSongId: Long?,
    isPlaying: Boolean,
    showSourceFilter: Boolean,
    isPaged: Boolean,
    onSongClick: (SongEntity) -> Unit,
    onFavoriteClick: (SongEntity) -> Unit,
    onBack: () -> Unit,
    onOpenAccount: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val assets = LocalContext.current.assets
    var filter by remember { mutableStateOf(LibrarySourceFilter.All) }
    var page by remember { mutableIntStateOf(0) }

    val filteredBySource = remember(songs, filter) {
        when (filter) {
            LibrarySourceFilter.All -> songs
            LibrarySourceFilter.Local -> songs.filter { !it.isRemote }
            LibrarySourceFilter.Online -> songs.filter { it.isOnline }
        }
    }
    val totalMin = remember(filteredBySource) {
        (filteredBySource.sumOf { it.durationMs ?: 0L } / 60000L).toInt()
    }
    val stats = if (totalMin > 0) {
        "${filteredBySource.size} ${stringResource(R.string.songs)} · $totalMin Min"
    } else {
        "${filteredBySource.size} ${stringResource(R.string.songs)}"
    }

    CategoryDetailWrapper(
        title = wrapperTitle,
        stats = stats,
        onBack = onBack,
        onOpenAccount = onOpenAccount,
        modifier = modifier,
    ) {
        val q = CategorySearch.query()
        val searched = remember(filteredBySource, q) {
            if (q.isEmpty()) {
                filteredBySource
            } else {
                filteredBySource.filter { CategorySearch.matches(q, it.title, it.artist) }
            }
        }

        val pageCount = if (isPaged && searched.isNotEmpty()) {
            ceil(searched.size / PagedSongsNotifier.PAGE_SIZE.toDouble()).toInt()
        } else {
            1
        }
        val clampedPage = page.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
        val displayed = remember(searched, clampedPage, isPaged, q) {
            if (!isPaged || q.isNotEmpty()) {
                searched
            } else {
                searched.drop(clampedPage * PagedSongsNotifier.PAGE_SIZE)
                    .take(PagedSongsNotifier.PAGE_SIZE)
            }
        }

        Column(modifier = Modifier.fillMaxSize()) {
            if (showSourceFilter && songs.any { it.isOnline }) {
                Box(
                    modifier = Modifier.padding(
                        start = AppSpacing.s20,
                        top = AppSpacing.s12,
                        end = AppSpacing.s20,
                        bottom = AppSpacing.s12,
                    ),
                ) {
                    FilterPill(
                        selected = filter,
                        onSelect = {
                            filter = it
                            page = 0
                        },
                    )
                }
            }

            if (displayed.isEmpty()) {
                EmptyStateCard(
                    icon = emptyIcon,
                    title = if (q.isNotEmpty()) stringResource(R.string.noSongsFound) else emptyTitle,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 180.dp),
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                ) {
                    items(displayed, key = { it.id }) { song ->
                        SongRow(
                            song = song,
                            isCurrent = song.id == currentSongId,
                            isPlaying = isPlaying && song.id == currentSongId,
                            onClick = { onSongClick(song) },
                            onFavoriteClick = { onFavoriteClick(song) },
                        )
                    }

                    if (isPaged && q.isEmpty() && pageCount > 1) {
                        item(key = "page_bar") {
                            HorizontalDivider(
                                thickness = 1.dp,
                                color = Color.White.copy(alpha = 0.1f),
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = AppSpacing.s8),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                IconButton(
                                    onClick = {
                                        TouchHaptics.selection(view)
                                        if (clampedPage > 0) page = clampedPage - 1
                                    },
                                    enabled = clampedPage > 0,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ChevronLeft,
                                        contentDescription = null,
                                        tint = if (clampedPage > 0) Color.White else Color.White.copy(alpha = 0.25f),
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                                Text(
                                    text = "${clampedPage + 1} / $pageCount",
                                    style = AppFonts.familyStyle(
                                        assets = assets,
                                        familyName = AppFonts.JOST,
                                        color = Color.White.copy(alpha = 0.7f),
                                        fontSize = 13.sp,
                                    ),
                                    modifier = Modifier.padding(horizontal = AppSpacing.s12),
                                )
                                IconButton(
                                    onClick = {
                                        TouchHaptics.selection(view)
                                        if (clampedPage + 1 < pageCount) page = clampedPage + 1
                                    },
                                    enabled = clampedPage + 1 < pageCount,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ChevronRight,
                                        contentDescription = null,
                                        tint = if (clampedPage + 1 < pageCount) Color.White else Color.White.copy(alpha = 0.25f),
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
