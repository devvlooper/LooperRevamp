package com.looper.music.ui.screens.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import com.looper.music.core.theme.AppIcons
import com.looper.music.core.theme.LooperAssetIcon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.core.defaults.NavbarStyle
import com.looper.music.core.theme.AppColors
import com.looper.music.core.theme.AppFonts
import com.looper.music.core.theme.AppRadius
import com.looper.music.core.theme.AppSpacing
import com.looper.music.data.db.AlbumEntity
import com.looper.music.data.db.ArtistEntity
import com.looper.music.data.db.PlaylistEntity
import com.looper.music.data.db.SongEntity
import com.looper.music.features.online.OnlineTrack
import com.looper.music.ui.components.ArtworkBox
import com.looper.music.ui.components.GenreCard
import com.looper.music.ui.components.PlaylistArtwork
import com.looper.music.ui.components.RecentSongPills
import com.looper.music.ui.components.SelectedAvatar
import com.looper.music.ui.components.SongRow
import kotlinx.coroutines.launch

@Composable
fun HomeTopBar(
    scrollOffsetPx: Float,
    isOnlineMode: Boolean,
    navbarStyle: NavbarStyle,
    profilePhotoPath: String?,
    onToggleOnlineMode: () -> Unit,
    onSearchClick: () -> Unit,
    onProfileClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val tuckDistancePx = with(density) { 120.dp.toPx() }
    val fraction = (scrollOffsetPx / tuckDistancePx).coerceIn(0f, 1f)
    val translateYPx = with(density) { (-20.dp * fraction).toPx() }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(Color.Black.copy(alpha = 0.72f * fraction))
            .padding(top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding())
            .graphicsLayer { translationY = translateYPx }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        SelectedAvatar(
            isOnlineMode = isOnlineMode,
            size = 42.dp,
            onClick = onToggleOnlineMode,
        )

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (navbarStyle == NavbarStyle.Classic) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(Color(0x33000000))
                        .clickable(onClick = onSearchClick),
                    contentAlignment = Alignment.Center,
                ) {
                    LooperAssetIcon(
                        assetPath = AppIcons.search,
                        contentDescription = "Search",
                        tint = Color.White,
                        size = AppIcons.miniPlayerIcon,
                    )
                }
            }

            SelectedAvatar(
                isOnlineMode = false,
                avatarPath = profilePhotoPath,
                size = 42.dp,
                onClick = onProfileClick,
            )
        }
    }
}

@Composable
fun HomeSectionHeader(
    eyebrow: String?,
    title: String,
    onPlayClick: (() -> Unit)? = null,
    onViewAllClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            if (!eyebrow.isNullOrBlank()) {
                Text(
                    text = eyebrow.uppercase(),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White.copy(alpha = 0.50f),
                    letterSpacing = 1.sp,
                )
            }
            Text(
                text = title,
                fontFamily = AppFonts.family(AppFonts.STACK_SANS_TEXT),
                fontWeight = FontWeight.Bold,
                fontSize = 22.sp,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            trailing?.invoke()
            if (onPlayClick != null) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.12f))
                        .clickable(onClick = onPlayClick),
                    contentAlignment = Alignment.Center,
                ) {
                    LooperAssetIcon(
                        assetPath = AppIcons.play,
                        contentDescription = "Play section",
                        tint = Color.White,
                        size = AppIcons.sizeSmall,
                    )
                }
            }
            if (onViewAllClick != null) {
                Text(
                    text = "View All",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(AppRadius.full))
                        .clickable(onClick = onViewAllClick)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
    }
}

@Composable
fun QuickPicksSection(
    songs: List<SongEntity>,
    showAlbum: Boolean,
    onSongClick: (SongEntity) -> Unit,
    onPlayAll: () -> Unit,
) {
    if (songs.isEmpty()) return
    val columns = songs.take(20).chunked(4)
    val rowState = rememberLazyListState()

    Column {
        HomeSectionHeader(
            eyebrow = "PICKS",
            title = "For You",
            onPlayClick = onPlayAll,
        )
        LazyRow(
            state = rowState,
            flingBehavior = rememberSnapFlingBehavior(lazyListState = rowState),
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(columns) { colSongs ->
                Column(
                    modifier = Modifier.width(312.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    colSongs.forEach { song ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onSongClick(song) }
                                .padding(vertical = 4.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ArtworkBox(
                                artPath = song.artPath,
                                contentDescription = song.title,
                                size = 42.dp,
                                cornerRadius = 6.dp,
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = song.title,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val sub = if (showAlbum && !song.album.isNullOrBlank()) {
                                    "${song.artist ?: "Unknown"} • ${song.album}"
                                } else {
                                    song.artist ?: "Unknown"
                                }
                                Text(
                                    text = sub,
                                    fontSize = 13.sp,
                                    color = Color.White.copy(alpha = 0.55f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun OnlineFeedSection(
    title: String,
    tracks: List<OnlineTrack>,
    isOnlineMode: Boolean,
    isLoading: Boolean = false,
    onTrackClick: (OnlineTrack) -> Unit,
) {
    Column {
        HomeSectionHeader(eyebrow = "YOUTUBE MUSIC", title = title)
        if (!isOnlineMode && tracks.isEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = 0.05f))
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.CloudOff,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.55f),
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "Offline mode — enable Internet & Streaming in Settings to load online shelves.",
                    fontSize = 13.sp,
                    color = Color.White.copy(alpha = 0.60f),
                )
            }
        } else if (isLoading && tracks.isEmpty()) {
            Text(
                text = "Loading YouTube Music shelves...",
                fontSize = 13.sp,
                color = Color.White.copy(alpha = 0.60f),
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
            )
        } else if (tracks.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(tracks, key = { it.videoId }) { track ->
                    Column(
                        modifier = Modifier
                            .width(128.dp)
                            .clickable { onTrackClick(track) },
                    ) {
                        ArtworkBox(
                            artPath = track.thumbnailUrl,
                            contentDescription = track.title,
                            size = 128.dp,
                            cornerRadius = 8.dp,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = track.title,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = track.artist,
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.55f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun HomePlaylistsSection(
    playlists: List<PlaylistEntity>,
    songsById: Map<Long, SongEntity>,
    onPlaylistClick: (PlaylistEntity) -> Unit,
    onViewAll: () -> Unit,
) {
    if (playlists.isEmpty()) return
    Column {
        HomeSectionHeader(
            eyebrow = "YOUR MIXES",
            title = "Playlists",
            onViewAllClick = onViewAll,
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(playlists, key = { it.id }) { playlist ->
                Column(
                    modifier = Modifier
                        .width(128.dp)
                        .clickable { onPlaylistClick(playlist) },
                ) {
                    PlaylistArtwork(
                        artPaths = playlist.songIds.mapNotNull { songsById[it.toLongOrNull()]?.artPath },
                        customCoverPath = playlist.coverPath,
                        size = 128.dp,
                        cornerRadius = 8.dp,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = playlist.name,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${playlist.songIds.size} songs",
                        fontSize = 12.sp,
                        color = Color.White.copy(alpha = 0.55f),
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
) {
    if (artists.isEmpty()) return
    val rowState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    Column {
        HomeSectionHeader(
            eyebrow = "CREATORS",
            title = "Artists",
            onViewAllClick = onViewAll,
            trailing = {
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    IconButton(
                        onClick = {
                            scope.launch {
                                val target = (rowState.firstVisibleItemIndex - 3).coerceAtLeast(0)
                                rowState.animateScrollToItem(target)
                            }
                        },
                        modifier = Modifier.size(30.dp),
                    ) {
                        LooperAssetIcon(
                            assetPath = AppIcons.back,
                            contentDescription = "Previous",
                            tint = Color.White.copy(alpha = 0.72f),
                            size = AppIcons.expandedPlayerSecondaryControl,
                        )
                    }
                    IconButton(
                        onClick = {
                            scope.launch {
                                val target = (rowState.firstVisibleItemIndex + 3).coerceAtMost((artists.size - 1).coerceAtLeast(0))
                                rowState.animateScrollToItem(target)
                            }
                        },
                        modifier = Modifier.size(30.dp),
                    ) {
                        LooperAssetIcon(
                            assetPath = AppIcons.settingsForward,
                            contentDescription = "Next",
                            tint = Color.White.copy(alpha = 0.72f),
                            size = AppIcons.expandedPlayerSecondaryControl,
                        )
                    }
                }
            },
        )
        LazyRow(
            state = rowState,
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(artists, key = { it.name }) { artist ->
                Column(
                    modifier = Modifier
                        .width(76.dp)
                        .clickable { onArtistClick(artist) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    ArtworkBox(
                        artPath = artist.artPath,
                        contentDescription = artist.name,
                        size = 60.dp,
                        cornerRadius = 30.dp,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = artist.name,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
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
) {
    if (albums.isEmpty()) return
    Column {
        HomeSectionHeader(
            eyebrow = "RECORDS",
            title = "Albums",
            onViewAllClick = onViewAll,
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(albums, key = { it.id }) { album ->
                Column(
                    modifier = Modifier
                        .width(128.dp)
                        .clickable { onAlbumClick(album) },
                ) {
                    ArtworkBox(
                        artPath = album.artPath,
                        contentDescription = album.name,
                        size = 128.dp,
                        cornerRadius = 4.dp,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = album.name,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = album.artist ?: "Unknown Artist",
                        fontSize = 12.sp,
                        color = Color.White.copy(alpha = 0.55f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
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
) {
    if (genres.isEmpty()) return
    Column {
        HomeSectionHeader(eyebrow = "MOODS & STYLES", title = "Genres")
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(genres, key = { it.first }) { (genre, genreSongs) ->
                GenreCard(
                    genre = genre,
                    songCount = genreSongs.size,
                    artPath = genreSongs.firstOrNull { !it.artPath.isNullOrBlank() }?.artPath,
                    onClick = { onGenreClick(genre) },
                )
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
) {
    if (songs.isEmpty()) return
    Column {
        HomeSectionHeader(
            eyebrow = "LIBRARY",
            title = "Songs",
            onViewAllClick = onViewAll,
        )
        songs.take(10).forEach { song ->
            SongRow(
                song = song,
                isCurrent = song.id == currentSongId,
                isPlaying = isPlaying && song.id == currentSongId,
                onClick = { onSongClick(song) },
                onFavoriteClick = { onFavoriteClick(song) },
            )
        }
    }
}

@Composable
fun HomeRecentSection(
    songs: List<SongEntity>,
    onSongClick: (SongEntity) -> Unit,
) {
    if (songs.isEmpty()) return
    Column {
        HomeSectionHeader(eyebrow = "HISTORY", title = "Recently Played")
        RecentSongPills(songs = songs.take(16), onSongClick = onSongClick)
    }
}

@Composable
fun LooperAnalyzeEntryCard(
    totalSongs: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = MaterialTheme.colorScheme.primary
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .clip(RoundedCornerShape(AppRadius.card))
            .background(Color.White.copy(alpha = 0.06f))
            .border(0.8.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(AppRadius.card))
            .clickable(onClick = onClick)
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
                contentDescription = "Looper Analyze",
                tint = accent,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Looper Analyze",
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
