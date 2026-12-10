package com.looper.music.ui.screens.home

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.looper.music.core.navigation.CollectionType
import com.looper.music.data.db.SongEntity
import com.looper.music.features.online.OnlineCollection
import com.looper.music.features.online.OnlineShelf
import com.looper.music.ui.MainViewModel

@Composable
fun HomeScreen(
    viewModel: MainViewModel,
    onOpenSearch: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenAccount: () -> Unit = onOpenSettings,
    onOpenSongsTab: () -> Unit = {},
    onOpenAnalyze: () -> Unit = {},
    onOpenCollection: (CollectionType, String) -> Unit = { _, _ -> },
    onOpenPlaylists: () -> Unit = { onOpenCollection(CollectionType.PLAYLIST, "") },
    onOpenAlbums: () -> Unit = { onOpenCollection(CollectionType.ALBUM, "") },
    onOpenArtists: () -> Unit = { onOpenCollection(CollectionType.ARTIST, "") },
    onOpenGenres: () -> Unit = { onOpenCollection(CollectionType.GENRE, "") },
    onOpenHistory: () -> Unit = onOpenSongsTab,
    onOpenOnlineSettings: () -> Unit = onOpenSettings,
    onOpenOnlineCollection: (OnlineCollection) -> Unit = { viewModel.playOnlineCollectionOrRadio(it) },
    onOpenOnlineViewAll: (OnlineShelf) -> Unit = {},
    onOpenTasteSetup: () -> Unit = {},
    onSongMore: (SongEntity) -> Unit = {},
    onReorderActiveChanged: ((() -> Unit)?) -> Unit = {},
    snackbarHostState: SnackbarHostState? = null,
    modifier: Modifier = Modifier,
) {
    AndroidHomeTab(
        viewModel = viewModel,
        onOpenSearch = onOpenSearch,
        onOpenSettings = onOpenSettings,
        onOpenAccount = onOpenAccount,
        onOpenSongsTab = onOpenSongsTab,
        onOpenAnalyze = onOpenAnalyze,
        onOpenCollection = onOpenCollection,
        onOpenPlaylists = onOpenPlaylists,
        onOpenAlbums = onOpenAlbums,
        onOpenArtists = onOpenArtists,
        onOpenGenres = onOpenGenres,
        onOpenHistory = onOpenHistory,
        onOpenOnlineSettings = onOpenOnlineSettings,
        onOpenOnlineCollection = onOpenOnlineCollection,
        onOpenOnlineViewAll = onOpenOnlineViewAll,
        onOpenTasteSetup = onOpenTasteSetup,
        onSongMore = onSongMore,
        onReorderActiveChanged = onReorderActiveChanged,
        snackbarHostState = snackbarHostState,
        modifier = modifier,
    )
}
