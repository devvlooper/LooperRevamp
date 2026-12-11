package com.looper.music.ui.screens.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.looper.music.R
import com.looper.music.core.theme.AppSpacing
import com.looper.music.data.db.SongEntity
import com.looper.music.ui.components.GenreCard

@Composable
fun GenresGrid(
    genres: List<Pair<String, List<SongEntity>>>,
    onGenreClick: (String) -> Unit,
    onBack: () -> Unit,
    onOpenAccount: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    GenresGridView(
        genres = genres,
        onGenreClick = onGenreClick,
        onBack = onBack,
        onOpenAccount = onOpenAccount,
        modifier = modifier,
    )
}

/**
 * 1:1 port of `GenresGridView` (`lib/ui/android/tabs/library/categories/genres_grid_view.dart`).
 */
@Composable
fun GenresGridView(
    genres: List<Pair<String, List<SongEntity>>>,
    onGenreClick: (String) -> Unit,
    onBack: () -> Unit,
    onOpenAccount: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    CategoryDetailWrapper(
        title = "Genres",
        stats = "${genres.size} ${stringResource(R.string.genres)}",
        onBack = onBack,
        onOpenAccount = onOpenAccount,
        modifier = modifier,
    ) {
        val q = CategorySearch.query()
        val filtered = remember(genres, q) {
            genres.filter { (name, _) -> CategorySearch.matches(q, name) }
        }

        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 156.dp),
            contentPadding = PaddingValues(
                start = AppSpacing.s24,
                end = AppSpacing.s24,
                top = AppSpacing.s24,
                bottom = 200.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(20.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(filtered, key = { it.first }) { (genre, genreSongs) ->
                GenreCard(
                    genre = genre,
                    songCount = genreSongs.size,
                    artPath = genreSongs.firstNotNullOfOrNull { it.artPath },
                    onClick = { onGenreClick(genre) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1.35f),
                )
            }
        }
    }
}
