package com.looper.music.ui.screens.home

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.R
import com.looper.music.artistAlbumLabel
import com.looper.music.core.theme.AppFonts
import com.looper.music.core.theme.AppIcons
import com.looper.music.core.theme.AppRadius
import com.looper.music.core.theme.AppSpacing
import com.looper.music.core.theme.LooperAssetIcon
import com.looper.music.data.db.AlbumEntity
import com.looper.music.data.db.ArtistEntity
import com.looper.music.data.db.PlaylistEntity
import com.looper.music.data.db.SongEntity
import com.looper.music.platform.TouchHaptics
import com.looper.music.ui.components.AppSkeleton
import com.looper.music.ui.components.GenreCard
import com.looper.music.ui.components.OptimizedImage
import com.looper.music.ui.components.PlaylistArtwork
import com.looper.music.ui.components.RecentSongPills
import com.looper.music.ui.components.SongArtwork
import com.looper.music.ui.components.SongRow
import com.looper.music.ui.components.skeletonBone
import kotlin.math.ceil
import kotlin.math.min

private val GENRE_CARD_WIDTH = 172.dp
private val GENRE_CARD_HEIGHT = (172f / 1.35f).dp
private val GENRE_ROW_HEIGHT = GENRE_CARD_HEIGHT + 16.dp

@Composable
fun QuickPicksSection(
    songs: List<SongEntity>,
    showAlbum: Boolean,
    onSongClick: (SongEntity) -> Unit,
    onPlayAll: () -> Unit,
    modifier: Modifier = Modifier,
    isFirstSection: Boolean = true,
    currentSongId: Long? = null,
    isPlaying: Boolean = false,
    onSongMore: ((SongEntity) -> Unit)? = null,
    onPlayFromIndex: ((List<SongEntity>, Int) -> Unit)? = null,
) {
    if (songs.isEmpty()) return
    val view = LocalView.current
    val rowsPerCol = 4
    val rowHeight = 56.dp
    val columnWidth = 312.dp
    val columns = remember(songs) {
        val total = songs.size
        val colCount = ceil(total / rowsPerCol.toFloat()).toInt()
        (0 until colCount).map { c ->
            val start = c * rowsPerCol
            val end = min((c + 1) * rowsPerCol, total)
            start to songs.subList(start, end)
        }
    }
    val rowState = rememberLazyListState()

    Column(modifier = modifier) {
        HomeSectionHeader(
            label = stringResource(R.string.homePicksLabel),
            title = stringResource(R.string.homeForYou),
            padding = PaddingValues(
                start = AppSpacing.s23,
                top = if (isFirstSection) 0.dp else AppSpacing.s36,
                end = AppSpacing.s16,
                bottom = AppSpacing.s19,
            ),
            trailing = {
                HomeRoundButton(
                    semanticLabel = stringResource(R.string.playAll),
                    onTap = {
                        TouchHaptics.medium(view)
                        onPlayAll()
                    },
                ) {
                    HomeSectionPlayIcon()
                }
            },
        )
        LazyRow(
            state = rowState,
            flingBehavior = rememberSnapFlingBehavior(lazyListState = rowState),
            contentPadding = PaddingValues(start = 25.dp, end = AppSpacing.s8),
            modifier = Modifier.height(rowHeight * rowsPerCol),
        ) {
            items(columns) { (startIndex, colSongs) ->
                Column(modifier = Modifier.width(columnWidth)) {
                    colSongs.forEachIndexed { localIdx, song ->
                        val globalIdx = startIndex + localIdx
                        PickRow(
                            song = song,
                            subtitle = artistAlbumLabel(song = song, showAlbum = showAlbum),
                            isCurrent = song.id == currentSongId,
                            isPlaying = isPlaying && song.id == currentSongId,
                            onTap = {
                                if (onPlayFromIndex != null) {
                                    onPlayFromIndex(songs, globalIdx)
                                } else {
                                    onSongClick(song)
                                }
                            },
                            onMore = { onSongMore?.invoke(song) },
                            modifier = Modifier.height(rowHeight),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PickRow(
    song: SongEntity,
    subtitle: String,
    isCurrent: Boolean,
    isPlaying: Boolean,
    onTap: () -> Unit,
    onMore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val moreDesc = stringResource(R.string.otherMenu)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AppRadius.xs))
            .combinedClickable(
                onClick = onTap,
                onLongClick = {
                    TouchHaptics.medium(view)
                    onMore()
                },
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SongArtwork(
            artPath = song.artPath,
            isCurrent = isCurrent,
            isPlaying = isPlaying,
            size = 42.dp,
            borderRadius = RoundedCornerShape(AppRadius.xs),
            indicatorSize = 18.dp,
        )
        Spacer(Modifier.width(AppSpacing.s12))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = homeCardTitle(),
            )
            if (subtitle.isNotEmpty()) {
                Text(
                    text = subtitle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = homeCardSub(),
                )
            }
        }
        IconButton(onClick = onMore) {
            Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = moreDesc,
                tint = Color.White,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
fun HomePlaylistsSection(
    playlists: List<PlaylistEntity>,
    songsById: Map<Long, SongEntity>,
    onPlaylistClick: (PlaylistEntity) -> Unit,
    onViewAll: () -> Unit,
    modifier: Modifier = Modifier,
    songsByPath: Map<String, SongEntity> = emptyMap(),
    loading: Boolean = false,
) {
    if (!loading && playlists.isEmpty()) return
    val view = LocalView.current
    if (loading && playlists.isEmpty()) {
        HomeCardRowSkeleton(modifier = modifier)
        return
    }

    val displayCount = min(15, playlists.size)
    val hasMore = playlists.size > 15
    val rowState = rememberLazyListState()
    val songsWord = stringResource(R.string.songs).lowercase()

    Column(modifier = modifier) {
        HomeSectionHeader(
            label = stringResource(R.string.homeYourOwn),
            title = stringResource(R.string.library),
            trailing = {
                HomeViewAllPill(
                    label = stringResource(R.string.viewAll),
                    onTap = {
                        TouchHaptics.medium(view)
                        onViewAll()
                    },
                )
            },
        )
        LazyRow(
            state = rowState,
            flingBehavior = rememberSnapFlingBehavior(lazyListState = rowState),
            contentPadding = PaddingValues(horizontal = 14.5.dp),
            modifier = Modifier.height(170.dp),
        ) {
            items(displayCount) { idx ->
                val playlist = playlists[idx]
                val artPaths = playlist.songPaths.mapNotNull { key ->
                    songsByPath[key]?.artPath ?: songsById[key.toLongOrNull()]?.artPath
                }
                Column(
                    modifier = Modifier
                        .padding(horizontal = 8.5.dp)
                        .width(128.dp)
                        .clip(RoundedCornerShape(AppRadius.xs))
                        .clickable {
                            TouchHaptics.light(view)
                            onPlaylistClick(playlist)
                        },
                    verticalArrangement = Arrangement.Center,
                ) {
                    PlaylistArtwork(
                        artPaths = artPaths,
                        customCoverPath = playlist.coverPath,
                        size = 128.dp,
                        cornerRadius = AppRadius.xs,
                    )
                    Spacer(Modifier.height(AppSpacing.s8))
                    Text(
                        text = playlist.name,
                        style = homeCardTitle(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = AppSpacing.s3),
                    )
                    Text(
                        text = "${playlist.songPaths.size} $songsWord",
                        style = homeCardSub(size = 15.sp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = AppSpacing.s3),
                    )
                }
            }
            if (hasMore) {
                item(key = "playlists_view_all") {
                    ViewAllEndCard(
                        width = 128.dp,
                        onTap = onViewAll,
                    )
                }
            }
        }
    }
}

@Composable
fun HomeArtistsSection(
    artists: List<ArtistEntity>,
    onArtistClick: (ArtistEntity) -> Unit,
    onViewAll: () -> Unit,
    modifier: Modifier = Modifier,
    loading: Boolean = false,
) {
    if (!loading && artists.isEmpty()) return
    if (loading && artists.isEmpty()) {
        HomeCardRowSkeleton(circle = true, modifier = modifier)
        return
    }
    val view = LocalView.current
    val density = LocalDensity.current
    val displayCount = min(15, artists.size)
    val hasMore = artists.size > 15
    val extentPx = with(density) { 98.dp.toPx() }

    ScrollControllerScope { rowState ->
        Column(modifier = modifier) {
            HomeSectionHeader(
                title = stringResource(R.string.artists),
                trailing = {
                    HomeRowArrows(
                        listState = rowState,
                        extentPx = extentPx,
                    )
                },
            )
            LazyRow(
                state = rowState,
                flingBehavior = rememberSnapFlingBehavior(lazyListState = rowState),
                contentPadding = PaddingValues(horizontal = 14.5.dp),
                modifier = Modifier.height(108.dp),
            ) {
                items(displayCount) { idx ->
                    val artist = artists[idx]
                    val img = artist.artistImageUrl
                    val isUrl = img != null && img.startsWith("http")
                    Column(
                        modifier = Modifier
                            .padding(horizontal = AppSpacing.s4)
                            .width(90.dp)
                            .clip(RoundedCornerShape(AppRadius.x4l))
                            .clickable {
                                TouchHaptics.light(view)
                                onArtistClick(artist)
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(60.dp)
                                .clip(CircleShape),
                        ) {
                            OptimizedImage(
                                imageUrl = if (isUrl) img else null,
                                imagePath = if (!isUrl) (img ?: artist.artPath) else null,
                                width = 60.dp,
                                height = 60.dp,
                                borderRadius = CircleShape,
                                fit = ContentScale.Crop,
                                placeholder = {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(Color.White.copy(alpha = 0.05f)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Person,
                                            contentDescription = null,
                                            tint = Color.White.copy(alpha = 0.38f),
                                            modifier = Modifier.size(22.dp),
                                        )
                                    }
                                },
                            )
                        }
                        Spacer(Modifier.height(AppSpacing.s10))
                        Text(
                            text = artist.name,
                            fontFamily = AppFonts.family(AppFonts.JOST),
                            color = Color.White,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
                if (hasMore) {
                    item(key = "artists_view_all") {
                        ViewAllEndCard(
                            width = 90.dp,
                            circle = true,
                            onTap = onViewAll,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun HomeAlbumsSection(
    albums: List<AlbumEntity>,
    onAlbumClick: (AlbumEntity) -> Unit,
    onViewAll: () -> Unit,
    modifier: Modifier = Modifier,
    loading: Boolean = false,
) {
    if (!loading && albums.isEmpty()) return
    if (loading && albums.isEmpty()) {
        HomeCardRowSkeleton(modifier = modifier)
        return
    }
    val view = LocalView.current
    val displayCount = min(15, albums.size)
    val hasMore = albums.size > 15
    val rowState = rememberLazyListState()
    val unknownArtist = stringResource(R.string.unknownArtist)

    Column(modifier = modifier) {
        HomeSectionHeader(
            title = stringResource(R.string.albums),
            trailing = {
                HomeViewAllPill(
                    label = stringResource(R.string.viewAll),
                    onTap = {
                        TouchHaptics.medium(view)
                        onViewAll()
                    },
                )
            },
        )
        LazyRow(
            state = rowState,
            flingBehavior = rememberSnapFlingBehavior(lazyListState = rowState),
            contentPadding = PaddingValues(horizontal = 14.5.dp),
            modifier = Modifier.height(190.dp),
        ) {
            items(displayCount) { idx ->
                val album = albums[idx]
                Column(
                    modifier = Modifier
                        .padding(horizontal = 8.5.dp)
                        .width(128.dp)
                        .clip(RoundedCornerShape(AppRadius.xs))
                        .clickable {
                            TouchHaptics.light(view)
                            onAlbumClick(album)
                        },
                    verticalArrangement = Arrangement.Center,
                ) {
                    OptimizedImage(
                        imagePath = album.artPath,
                        width = 128.dp,
                        height = 128.dp,
                        borderRadius = RoundedCornerShape(AppRadius.xs),
                        fit = ContentScale.Crop,
                        modifier = Modifier.aspectRatio(1f),
                    )
                    Spacer(Modifier.height(AppSpacing.s8))
                    Text(
                        text = album.name,
                        style = homeCardTitle(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = AppSpacing.s3),
                    )
                    Text(
                        text = album.year?.toString() ?: album.artist ?: unknownArtist,
                        style = homeCardSub(size = 15.sp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = AppSpacing.s3),
                    )
                }
            }
            if (hasMore) {
                item(key = "albums_view_all") {
                    ViewAllEndCard(
                        width = 128.dp,
                        onTap = onViewAll,
                    )
                }
            }
        }
    }
}

@Composable
fun HomeGenresSection(
    genres: List<Pair<String, List<SongEntity>>>,
    onGenreClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    onViewAll: (() -> Unit)? = null,
    loading: Boolean = false,
) {
    if (!loading && genres.isEmpty()) return
    if (loading && genres.isEmpty()) {
        HomeCardRowSkeleton(modifier = modifier)
        return
    }
    val view = LocalView.current
    val displayCount = min(15, genres.size)
    val hasMore = genres.size > 15
    val rowState = rememberLazyListState()

    Column(modifier = modifier) {
        HomeSectionHeader(
            title = stringResource(R.string.genres),
            trailing = if (onViewAll != null) {
                {
                    HomeViewAllPill(
                        label = stringResource(R.string.viewAll),
                        onTap = {
                            TouchHaptics.medium(view)
                            onViewAll()
                        },
                    )
                }
            } else {
                null
            },
        )
        LazyRow(
            state = rowState,
            flingBehavior = rememberSnapFlingBehavior(lazyListState = rowState),
            contentPadding = PaddingValues(horizontal = 14.5.dp),
            modifier = Modifier.height(GENRE_ROW_HEIGHT),
        ) {
            items(displayCount) { idx ->
                val (genre, genreSongs) = genres[idx]
                Box(
                    modifier = Modifier
                        .padding(horizontal = AppSpacing.s6, vertical = AppSpacing.s8)
                        .width(GENRE_CARD_WIDTH),
                ) {
                    GenreCard(
                        genre = genre,
                        songCount = genreSongs.size,
                        artPath = genreSongs.firstOrNull { !it.artPath.isNullOrBlank() }?.artPath,
                        hapticOnTap = true,
                        onClick = { onGenreClick(genre) },
                    )
                }
            }
            if (hasMore && onViewAll != null) {
                item(key = "genres_view_all") {
                    ViewAllEndCard(
                        width = GENRE_CARD_WIDTH,
                        boxHeight = GENRE_CARD_HEIGHT,
                        onTap = onViewAll,
                    )
                }
            }
        }
    }
}

@Composable
fun HomeSongsSection(
    songs: List<SongEntity>,
    currentSongId: Long?,
    isPlaying: Boolean,
    onSongClick: (SongEntity) -> Unit,
    onFavoriteClick: (SongEntity) -> Unit,
    onViewAll: () -> Unit,
    modifier: Modifier = Modifier,
    onSongMore: ((SongEntity) -> Unit)? = null,
) {
    if (songs.isEmpty()) return
    val view = LocalView.current
    Column(modifier = modifier) {
        HomeSectionHeader(
            title = stringResource(R.string.songs),
            trailing = {
                HomeViewAllPill(
                    label = stringResource(R.string.viewAll),
                    onTap = {
                        TouchHaptics.light(view)
                        onViewAll()
                    },
                )
            },
        )
        songs.take(10).forEach { song ->
            SongRow(
                song = song,
                isCurrent = song.id == currentSongId,
                showAlbum = true,
                isPlaying = isPlaying && song.id == currentSongId,
                onClick = { onSongClick(song) },
                onFavoriteClick = { onFavoriteClick(song) },
                onMoreClick = onSongMore?.let { cb -> { cb(song) } },
            )
        }
        Spacer(Modifier.height(AppSpacing.s16))
    }
}

@Composable
fun HomeRecentSection(
    songs: List<SongEntity>,
    onSongClick: (SongEntity) -> Unit,
    modifier: Modifier = Modifier,
    onViewAll: (() -> Unit)? = null,
    currentSongId: Long? = null,
    isPlaying: Boolean = false,
) {
    if (songs.isEmpty()) return
    val view = LocalView.current
    Column(modifier = modifier) {
        HomeSectionHeader(
            title = stringResource(R.string.recentPlayed),
            trailing = if (onViewAll != null) {
                {
                    HomeViewAllPill(
                        label = stringResource(R.string.viewAll),
                        onTap = {
                            TouchHaptics.light(view)
                            onViewAll()
                        },
                    )
                }
            } else {
                null
            },
        )
        RecentSongPills(
            songs = songs,
            horizontalPadding = 16.dp,
            currentSongId = currentSongId,
            isPlaying = isPlaying,
            onSongClick = onSongClick,
        )
        Spacer(Modifier.height(AppSpacing.s16))
    }
}

@Composable
private fun ViewAllEndCard(
    width: Dp,
    onTap: () -> Unit,
    circle: Boolean = false,
    boxHeight: Dp = if (circle) 60.dp else width,
) {
    val view = LocalView.current
    val shape = if (circle) CircleShape else RoundedCornerShape(AppRadius.xs)
    Column(
        modifier = Modifier
            .padding(horizontal = AppSpacing.s6)
            .width(width)
            .clip(RoundedCornerShape(if (circle) 30.dp else 5.dp))
            .clickable {
                TouchHaptics.light(view)
                onTap()
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(width = if (circle) 60.dp else width, height = boxHeight)
                .clip(shape)
                .background(Color.White.copy(alpha = 0.05f))
                .border(1.dp, Color.White.copy(alpha = 0.12f), shape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(26.dp),
            )
        }
        Spacer(Modifier.height(AppSpacing.s8))
        Text(
            text = stringResource(R.string.viewAll),
            fontFamily = AppFonts.family(AppFonts.JOST),
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}

@Composable
fun HomeCardRowSkeleton(
    modifier: Modifier = Modifier,
    circle: Boolean = false,
) {
    AppSkeleton(modifier = modifier) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = AppSpacing.s23,
                        top = AppSpacing.s36,
                        end = AppSpacing.s16,
                        bottom = AppSpacing.s16,
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 120.dp, height = 24.dp)
                        .clip(RoundedCornerShape(AppRadius.sm))
                        .skeletonBone(),
                )
                Spacer(Modifier.weight(1f))
                Box(
                    modifier = Modifier
                        .size(width = 86.dp, height = 41.dp)
                        .clip(CircleShape)
                        .skeletonBone(),
                )
            }
            LazyRow(
                userScrollEnabled = false,
                contentPadding = PaddingValues(horizontal = 14.5.dp),
                modifier = Modifier.height(if (circle) 108.dp else 180.dp),
            ) {
                items(5) {
                    if (circle) {
                        Column(
                            modifier = Modifier
                                .padding(horizontal = AppSpacing.s4)
                                .width(90.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(60.dp)
                                    .clip(CircleShape)
                                    .skeletonBone(),
                            )
                            Spacer(Modifier.height(AppSpacing.s10))
                            Box(
                                modifier = Modifier
                                    .size(width = 64.dp, height = 14.dp)
                                    .clip(RoundedCornerShape(AppRadius.xs))
                                    .skeletonBone(),
                            )
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .padding(horizontal = 8.5.dp)
                                .width(128.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(128.dp)
                                    .clip(RoundedCornerShape(AppRadius.xs))
                                    .skeletonBone(),
                            )
                            Spacer(Modifier.height(AppSpacing.s8))
                            Box(
                                modifier = Modifier
                                    .size(width = 96.dp, height = 14.dp)
                                    .clip(RoundedCornerShape(AppRadius.xs))
                                    .skeletonBone(),
                            )
                            Spacer(Modifier.height(AppSpacing.s4))
                            Box(
                                modifier = Modifier
                                    .size(width = 64.dp, height = 12.dp)
                                    .clip(RoundedCornerShape(AppRadius.xs))
                                    .skeletonBone(),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun HomeSkeletonScreen(modifier: Modifier = Modifier) {
    AppSkeleton(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(380.dp)
                    .skeletonBone(),
            )
            HomeCardRowSkeleton()
            HomeCardRowSkeleton(circle = true)
        }
    }
}

@Composable
fun LooperAnalyzeEntryCard(
    totalSongs: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val accent = MaterialTheme.colorScheme.primary
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .clip(RoundedCornerShape(AppRadius.card))
            .background(Color.White.copy(alpha = 0.06f))
            .border(0.8.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(AppRadius.card))
            .clickable {
                TouchHaptics.light(view)
                onClick()
            }
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(accent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoGraph,
                contentDescription = stringResource(R.string.looperAnalyze),
                tint = accent,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.looperAnalyze),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
            )
            Text(
                text = "Listening insights across $totalSongs tracks",
                fontSize = 13.sp,
                color = Color.White.copy(alpha = 0.60f),
            )
        }
        LooperAssetIcon(
            assetPath = AppIcons.settingsForward,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.55f),
            size = AppIcons.sizeSmall,
        )
    }
}
