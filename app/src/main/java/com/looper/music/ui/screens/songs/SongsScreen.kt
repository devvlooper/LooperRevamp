package com.looper.music.ui.screens.songs

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.looper.music.data.db.SongEntity
import com.looper.music.ui.MainViewModel

@Composable
fun SongsScreen(
    viewModel: MainViewModel,
    onOpenSearch: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenArtist: (String) -> Unit = {},
    onOpenSongInfo: (SongEntity) -> Unit = {},
    onOpenEqualizer: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    AndroidSongsTab(
        viewModel = viewModel,
        onOpenSearch = onOpenSearch,
        onOpenSettings = onOpenSettings,
        onOpenArtist = onOpenArtist,
        onOpenSongInfo = onOpenSongInfo,
        onOpenEqualizer = onOpenEqualizer,
        modifier = modifier,
    )
}
