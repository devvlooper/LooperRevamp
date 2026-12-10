package com.looper.music.ui.screens.songs

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.R
import com.looper.music.core.defaults.LibrarySortOption
import com.looper.music.core.motion.ListWave
import com.looper.music.core.motion.WaveItem
import com.looper.music.core.theme.AppCurves
import com.looper.music.core.theme.AppDurations
import com.looper.music.core.theme.AppFonts
import com.looper.music.core.theme.AppSpacing
import com.looper.music.core.utils.Motion
import com.looper.music.data.db.PlaylistEntity
import com.looper.music.data.db.SongEntity
import com.looper.music.data.scanner.songFullPlays
import com.looper.music.ui.components.AppRefreshIndicator
import com.looper.music.ui.components.AppSkeleton
import com.looper.music.ui.components.EnrichmentIndicator
import com.looper.music.ui.components.FastScroller
import com.looper.music.ui.components.RoundIconButton
import com.looper.music.ui.components.TabHeaderFade
import com.looper.music.ui.components.fastScrollLetter
import com.looper.music.ui.components.skeletonBone
import com.looper.music.ui.sheets.AddToPlaylistSheet

private const val SKELETON_ROWS = 6

/**
 * Songs list matching `lib/features/library/presentation/widgets/songs/songs_list.dart`:
 * - Header with `N Songs`, centered [EnrichmentIndicator], and [RoundIconButton] sort trigger
 * - Long-press multi-select mode swapping header to selection bar (`Close`, count, `Select All`, `Favorite`, `Add to Playlist`, `Share`, `Delete`)
 * - [FastScroller] with letter/year/playCount/fullPlays label bubble
 * - [ListWave] / [WaveItem] staggered arrival + [RowReveal] skeleton-to-song fade
 */
@Composable
fun SongsList(
    songs: List<SongEntity>,
    onSongClick: (SongEntity) -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    currentSongId: Long? = null,
    isPlaying: Boolean = false,
    sortStrategy: LibrarySortOption = LibrarySortOption.Title,
    showAlbumNextToArtist: Boolean = false,
    isLibrarySongs: Boolean = true,
    showEnrichmentIndicator: Boolean = false,
    pendingEnrichmentCount: Int = 0,
    loading: Boolean = false,
    totalCount: Int? = null,
    wave: Boolean = true,
    isRefreshing: Boolean = false,
    searchQuery: String? = null,
    playlist: PlaylistEntity? = null,
    hideHeader: Boolean = false,
    seeThroughBackground: Boolean = false,
    playlists: List<PlaylistEntity> = emptyList(),
    uncachedVideoIds: Set<String> = emptySet(),
    onRefresh: (() -> Unit)? = null,
    onOpenSort: () -> Unit = {},
    onOpenArtist: (String) -> Unit = {},
    onToggleFavorite: (SongEntity) -> Unit = {},
    onMoreClick: (SongEntity) -> Unit = {},
    onBulkFavorite: (List<SongEntity>, Boolean) -> Unit = { _, _ -> },
    onBulkAddToPlaylist: (PlaylistEntity, List<SongEntity>) -> Unit = { _, _ -> },
    onCreatePlaylistWithSongs: (String, List<SongEntity>) -> Unit = { _, _ -> },
    onBulkShare: (List<SongEntity>) -> Unit = {},
    onBulkDelete: (List<SongEntity>) -> Unit = {},
    onShowMessage: ((String) -> Unit)? = null,
    onSelectionStateChanged: ((Boolean, () -> Unit) -> Unit)? = null,
    onEndReached: (() -> Unit)? = null,
    footer: (@Composable () -> Unit)? = null,
) {
    val context = LocalContext.current
    var selectedPaths by remember { mutableStateOf(setOf<String>()) }
    val isSelecting = selectedPaths.isNotEmpty()
    var showAddToPlaylistSheet by remember { mutableStateOf(false) }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }

    val selectedSongs = remember(songs, selectedPaths) {
        songs.filter { it.path in selectedPaths }
    }

    LaunchedEffect(isSelecting) {
        onSelectionStateChanged?.invoke(isSelecting) { selectedPaths = emptySet() }
    }

    BackHandler(enabled = isSelecting) {
        selectedPaths = emptySet()
    }

    var previousLoading by remember { mutableStateOf(loading) }
    var previousCount by remember { mutableIntStateOf(songs.size) }
    var revealFrom by remember { mutableIntStateOf(1 shl 28) }
    if (previousLoading && songs.size > previousCount) {
        revealFrom = previousCount
    }
    previousLoading = loading
    previousCount = songs.size

    val hasFooter = footer != null && !loading
    val rowCount = songs.size + (if (loading) SKELETON_ROWS else 0) + (if (hasFooter) 1 else 0)

    val showHeaderFade by remember(listState) {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0
        }
    }

    val listContent: @Composable () -> Unit = {
        Column(modifier = modifier.fillMaxSize()) {
            AnimatedContent(
                targetState = isSelecting,
                transitionSpec = {
                    fadeIn(tween(AppDurations.short4)) togetherWith fadeOut(tween(AppDurations.short4))
                },
                label = "songsListHeader",
            ) { selecting ->
                if (selecting) {
                    SelectionBar(
                        selectedCount = selectedPaths.size,
                        onClose = { selectedPaths = emptySet() },
                        onSelectAll = { selectedPaths = songs.map { it.path }.toSet() },
                        onFavorite = {
                            val makeFav = selectedSongs.any { !it.isFavorite }
                            onBulkFavorite(selectedSongs, makeFav)
                            selectedPaths = emptySet()
                        },
                        onAddToPlaylists = { showAddToPlaylistSheet = true },
                        onShare = {
                            onBulkShare(selectedSongs)
                            selectedPaths = emptySet()
                        },
                        onDelete = { showDeleteConfirmDialog = true },
                    )
                } else if (!hideHeader) {
                    SongsListHeader(
                        count = if (loading || footer != null) (totalCount ?: songs.size) else songs.size,
                        showEnrichmentIndicator = showEnrichmentIndicator,
                        pendingEnrichmentCount = pendingEnrichmentCount,
                        onOpenSort = onOpenSort,
                    )
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                val scrollableList: @Composable () -> Unit = {
                    Box(modifier = Modifier.fillMaxSize()) {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(top = AppSpacing.s8, bottom = 180.dp),
                        ) {
                            items(
                                count = rowCount,
                                key = { index ->
                                    when {
                                        hasFooter && index == songs.size -> "songs_footer"
                                        index >= songs.size -> "skeleton_$index"
                                        else -> songs[index].path
                                    }
                                },
                            ) { index ->
                                if (onEndReached != null && index >= songs.size - 20) {
                                    LaunchedEffect(songs.size) {
                                        onEndReached()
                                    }
                                }
                                when {
                                    hasFooter && index == songs.size -> footer?.invoke()
                                    index >= songs.size -> AppSkeleton { SongRowSkeleton(index = index) }
                                    else -> {
                                        val song = songs[index]
                                        val isUncachedOnline = song.isOnline && (song.videoId.orEmpty() in uncachedVideoIds)
                                        val tile: @Composable () -> Unit = {
                                            WaveItem(index = index, enabled = wave) {
                                                SongTile(
                                                    song = song,
                                                    songs = songs,
                                                    showAlbum = true,
                                                    showAlbumNextToArtist = showAlbumNextToArtist,
                                                    searchQuery = searchQuery,
                                                    playlist = playlist,
                                                    selectionMode = isSelecting,
                                                    selected = song.path in selectedPaths,
                                                    isCurrent = currentSongId == song.id,
                                                    isPlaying = isPlaying && currentSongId == song.id,
                                                    isUncachedOnline = isUncachedOnline,
                                                    onTap = { onSongClick(song) },
                                                    onToggleSelect = {
                                                        selectedPaths = if (song.path in selectedPaths) {
                                                            selectedPaths - song.path
                                                        } else {
                                                            selectedPaths + song.path
                                                        }
                                                    },
                                                    onEnterSelection = if (loading) {
                                                        null
                                                    } else {
                                                        { selectedPaths = selectedPaths + song.path }
                                                    },
                                                    onArtistClick = onOpenArtist,
                                                    onFavoriteClick = { onToggleFavorite(song) },
                                                    onMoreClick = { onMoreClick(song) },
                                                    onShowMessage = onShowMessage,
                                                )
                                            }
                                        }
                                        RowReveal(animate = loading && index >= revealFrom) {
                                            tile()
                                        }
                                    }
                                }
                            }
                        }

                        FastScroller(
                            listState = listState,
                            itemCount = rowCount,
                            padding = PaddingValues(top = AppSpacing.s8, bottom = 180.dp),
                            labelForIndex = { idx ->
                                if (!isLibrarySongs || idx >= songs.size) {
                                    ""
                                } else {
                                    val s = songs[idx]
                                    when (sortStrategy) {
                                        LibrarySortOption.Title -> fastScrollLetter(s.title)
                                        LibrarySortOption.Artist -> fastScrollLetter(s.artist)
                                        LibrarySortOption.Album -> fastScrollLetter(s.album)
                                        LibrarySortOption.Year -> s.year?.toString() ?: "#"
                                        LibrarySortOption.PlayCount -> "${s.playCount}"
                                        LibrarySortOption.FullPlays -> String.format("%.1f", songFullPlays(s))
                                        LibrarySortOption.DateAdded,
                                        LibrarySortOption.Duration,
                                        LibrarySortOption.LastPlayed -> ""
                                    }
                                }
                            },
                        )

                        TabHeaderFade(
                            visible = showHeaderFade,
                            seeThrough = seeThroughBackground,
                            modifier = Modifier.align(Alignment.TopCenter),
                        )
                    }
                }

                if (onRefresh != null) {
                    AppRefreshIndicator(
                        isRefreshing = isRefreshing,
                        onRefresh = onRefresh,
                    ) {
                        scrollableList()
                    }
                } else {
                    scrollableList()
                }
            }
        }
    }

    if (wave) {
        ListWave(key = Unit) {
            listContent()
        }
    } else {
        listContent()
    }

    if (showAddToPlaylistSheet) {
        val picked = selectedSongs
        AddToPlaylistSheet(
            playlists = playlists,
            memberPlaylistIds = emptySet(),
            onTogglePlaylist = { targetPlaylist, _ ->
                onBulkAddToPlaylist(targetPlaylist, picked)
                showAddToPlaylistSheet = false
                selectedPaths = emptySet()
                onShowMessage?.invoke(context.getString(R.string.addedTo, targetPlaylist.name))
            },
            onCreatePlaylist = { newName ->
                onCreatePlaylistWithSongs(newName, picked)
                showAddToPlaylistSheet = false
                selectedPaths = emptySet()
                onShowMessage?.invoke(context.getString(R.string.addedTo, newName))
            },
            onDismiss = { showAddToPlaylistSheet = false },
        )
    }

    if (showDeleteConfirmDialog) {
        val count = selectedSongs.size
        val assets = context.assets
        AlertDialog(
            onDismissRequest = { showDeleteConfirmDialog = false },
            title = { Text(stringResource(R.string.deleteSong)) },
            text = { Text("${stringResource(R.string.deleteSongConfirm)} ($count)") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirmDialog = false
                        val toDelete = selectedSongs
                        selectedPaths = emptySet()
                        onBulkDelete(toDelete)
                    },
                ) {
                    Text(
                        text = stringResource(R.string.delete),
                        style = AppFonts.familyStyle(
                            assets = assets,
                            familyName = AppFonts.JOST,
                            color = Color.Red,
                        ),
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirmDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun SongsListHeader(
    count: Int,
    showEnrichmentIndicator: Boolean,
    pendingEnrichmentCount: Int,
    onOpenSort: () -> Unit,
) {
    val assets = LocalContext.current.assets
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = AppSpacing.s24,
                top = AppSpacing.s4,
                end = AppSpacing.s20,
                bottom = AppSpacing.s4,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = "$count ${stringResource(R.string.songs)}",
            style = AppFonts.familyStyle(
                assets = assets,
                familyName = AppFonts.JOST,
                color = Color.White.copy(alpha = 0.50f),
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
            ),
        )

        if (showEnrichmentIndicator) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = AppSpacing.s8),
                contentAlignment = Alignment.Center,
            ) {
                EnrichmentIndicator(pendingCount = pendingEnrichmentCount)
            }
        }

        RoundIconButton(
            icon = Icons.Rounded.FilterList,
            tooltip = stringResource(R.string.sortBy),
            onTap = onOpenSort,
        )
    }
}

@Composable
private fun SelectionBar(
    selectedCount: Int,
    onClose: () -> Unit,
    onSelectAll: () -> Unit,
    onFavorite: () -> Unit,
    onAddToPlaylists: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
) {
    val assets = LocalContext.current.assets
    val accent = MaterialTheme.colorScheme.primary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.s8, vertical = AppSpacing.s4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onClose) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = stringResource(R.string.cancel),
                tint = Color.White,
                modifier = Modifier.size(20.dp),
            )
        }
        Text(
            text = "$selectedCount",
            style = AppFonts.familyStyle(
                assets = assets,
                familyName = AppFonts.JOST,
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onSelectAll) {
            Text(stringResource(R.string.selectAll))
        }
        IconButton(onClick = onFavorite) {
            Icon(
                imageVector = Icons.Rounded.FavoriteBorder,
                contentDescription = stringResource(R.string.addToFavorites),
                tint = accent,
                modifier = Modifier.size(20.dp),
            )
        }
        IconButton(onClick = onAddToPlaylists) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                contentDescription = stringResource(R.string.addToPlaylists),
                tint = accent,
                modifier = Modifier.size(20.dp),
            )
        }
        IconButton(onClick = onShare) {
            Icon(
                imageVector = Icons.Rounded.Share,
                contentDescription = stringResource(R.string.share),
                tint = accent,
                modifier = Modifier.size(20.dp),
            )
        }
        IconButton(onClick = onDelete) {
            Icon(
                imageVector = Icons.Rounded.DeleteOutline,
                contentDescription = stringResource(R.string.delete),
                tint = Color(0xFFFF5252),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun RowReveal(
    animate: Boolean,
    content: @Composable () -> Unit,
) {
    if (!animate || Motion.reducedOf()) {
        content()
        return
    }
    val alpha = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        alpha.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = AppDurations.medium1, easing = AppCurves.easeOut),
        )
    }
    Box(modifier = Modifier.graphicsLayer { this.alpha = alpha.value }) {
        content()
    }
}

@Composable
fun SongRowSkeleton(
    index: Int = 0,
    modifier: Modifier = Modifier,
) {
    val widths = remember {
        listOf(
            190.dp to 120.dp,
            150.dp to 95.dp,
            220.dp to 140.dp,
            170.dp to 80.dp,
            205.dp to 125.dp,
            135.dp to 105.dp,
            180.dp to 90.dp,
            160.dp to 130.dp,
        )
    }
    val (titleW, subW) = widths[index % widths.size]
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.s16, vertical = AppSpacing.s8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(4.dp))
                .skeletonBone(),
        )
        Spacer(Modifier.width(AppSpacing.s16))
        Column {
            Box(
                modifier = Modifier
                    .width(titleW)
                    .height(15.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .skeletonBone(),
            )
            Spacer(Modifier.height(AppSpacing.s6))
            Box(
                modifier = Modifier
                    .width(subW)
                    .height(12.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .skeletonBone(),
            )
        }
    }
}
