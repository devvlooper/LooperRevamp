package com.looper.music.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.looper.music.R

/**
 * 1:1 port of `EmptyLibraryView` (`lib/ui/android/widgets/empty_library_view.dart`).
 */
@Composable
fun EmptyLibraryView(
    onScanClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    EmptyStateCard(
        icon = Icons.Rounded.LibraryMusic,
        title = stringResource(R.string.noSongsFound),
        action = {
            TextButton(onClick = onScanClick) {
                Text(stringResource(R.string.scanLibrary))
            }
        },
        modifier = modifier,
    )
}
