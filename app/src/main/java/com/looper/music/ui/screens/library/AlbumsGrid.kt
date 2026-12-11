package com.looper.music.ui.screens.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.R
import com.looper.music.core.motion.subtlePressScale
import com.looper.music.core.theme.AppFonts
import com.looper.music.core.theme.AppRadius
import com.looper.music.core.theme.AppSpacing
import com.looper.music.data.db.AlbumEntity
import com.looper.music.data.db.SongEntity
import com.looper.music.platform.TouchHaptics
import com.looper.music.ui.components.EmptyStateCard
import com.looper.music.ui.components.FilterPill
import com.looper.music.ui.components.LibrarySourceFilter
import com.looper.music.ui.components.OptimizedImage

@Composable
fun AlbumsGrid(
    albums: List<AlbumEntity>,
    songs: List<SongEntity> = emptyList(),
    onAlbumClick: (AlbumEntity) -> Unit,
    onBack: () -> Unit,
    onOpenAccount: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    AlbumsGridView(
        albums = albums,
        songs = songs,
        onAlbumClick = onAlbumClick,
        onBack = onBack,
        onOpenAccount = onOpenAccount,
        modifier = modifier,
    )
}

/**
 * 1:1 port of `AlbumsGridView` (`lib/ui/android/tabs/library/categories/albums_grid_view.dart`).
 */
@Composable
fun AlbumsGridView(
    albums: List<AlbumEntity>,
    songs: List<SongEntity> = emptyList(),
    onAlbumClick: (AlbumEntity) -> Unit,
    onBack: () -> Unit,
    onOpenAccount: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val assets = LocalContext.current.assets
    var filter by remember { mutableStateOf(LibrarySourceFilter.All) }

    CategoryDetailWrapper(
        title = "Albums",
        stats = "${albums.size} ${stringResource(R.string.albums)}",
        onBack = onBack,
        onOpenAccount = onOpenAccount,
        modifier = modifier,
    ) {
        val q = CategorySearch.query()
        val displayLocal = remember(albums, q, filter) {
            if (filter == LibrarySourceFilter.Online) {
                emptyList()
            } else {
                albums.filter { CategorySearch.matches(q, it.name, it.artist) }
            }
        }

        if (albums.isEmpty()) {
            EmptyStateCard(
                icon = Icons.Rounded.Album,
                title = stringResource(R.string.noAlbumsFound),
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                if (songs.any { it.isOnline }) {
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
                            onSelect = { filter = it },
                        )
                    }
                }

                if (displayLocal.isEmpty()) {
                    EmptyStateCard(
                        icon = Icons.Rounded.Album,
                        title = stringResource(R.string.noAlbumsFound),
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 156.dp),
                        contentPadding = PaddingValues(
                            start = 24.dp,
                            end = 24.dp,
                            top = AppSpacing.s20,
                            bottom = 200.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(24.dp),
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(displayLocal, key = { it.id }) { album ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .subtlePressScale(pressedScale = 0.96f)
                                    .clickable {
                                        TouchHaptics.light(view)
                                        onAlbumClick(album)
                                    },
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(1f)
                                        .clip(RoundedCornerShape(AppRadius.xl))
                                        .background(Color.White.copy(alpha = 0.08f)),
                                ) {
                                    OptimizedImage(
                                        imagePath = album.artPath,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                                Spacer(Modifier.height(AppSpacing.s12))
                                Text(
                                    text = album.name,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = AppFonts.familyStyle(
                                        assets = assets,
                                        familyName = AppFonts.JOST,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp,
                                        color = Color.White,
                                    ),
                                )
                                Text(
                                    text = album.artist ?: stringResource(R.string.unknownArtist),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = AppFonts.familyStyle(
                                        assets = assets,
                                        familyName = AppFonts.JOST,
                                        color = Color.White.copy(alpha = 0.5f),
                                        fontSize = 13.sp,
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
