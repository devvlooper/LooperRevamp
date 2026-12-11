package com.looper.music.ui.screens.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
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
import com.looper.music.core.theme.AppFonts
import com.looper.music.core.theme.AppRadius
import com.looper.music.core.theme.AppSpacing
import com.looper.music.data.db.SongEntity
import com.looper.music.platform.TouchHaptics
import java.io.File

@Composable
fun FoldersList(
    songs: List<SongEntity>,
    onFolderClick: (String) -> Unit,
    onBack: () -> Unit,
    onOpenAccount: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    FoldersListView(
        songs = songs,
        onFolderClick = onFolderClick,
        onBack = onBack,
        onOpenAccount = onOpenAccount,
        modifier = modifier,
    )
}

/**
 * 1:1 port of `FoldersListView` (`lib/ui/android/tabs/library/categories/folders_list_view.dart`).
 */
@Composable
fun FoldersListView(
    songs: List<SongEntity>,
    onFolderClick: (String) -> Unit,
    onBack: () -> Unit,
    onOpenAccount: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val assets = LocalContext.current.assets
    val foldersMap = remember(songs) {
        songs.filter { !it.isRemote }
            .groupBy { File(it.path).parent ?: "" }
            .filterKeys { it.isNotEmpty() }
    }

    CategoryDetailWrapper(
        title = "Folders",
        stats = "${foldersMap.size} ${stringResource(R.string.folders)}",
        onBack = onBack,
        onOpenAccount = onOpenAccount,
        modifier = modifier,
    ) {
        val q = CategorySearch.query()
        val folders = remember(foldersMap, q) {
            foldersMap.keys
                .filter { CategorySearch.matches(q, it) }
                .sorted()
        }

        LazyColumn(
            contentPadding = PaddingValues(
                start = AppSpacing.s16,
                end = AppSpacing.s16,
                top = AppSpacing.s16,
                bottom = 200.dp,
            ),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(folders, key = { it }) { folderPath ->
                val folderName = File(folderPath).name.ifEmpty { folderPath }
                val folderSongs = foldersMap[folderPath].orEmpty()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(AppRadius.lg))
                        .clickable {
                            TouchHaptics.light(view)
                            onFolderClick(folderPath)
                        }
                        .padding(horizontal = AppSpacing.s12, vertical = AppSpacing.s12),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Folder,
                        contentDescription = null,
                        tint = Color(0xFFFFD740), // Colors.amberAccent
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(Modifier.width(AppSpacing.s14))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = folderName,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = AppFonts.familyStyle(
                                assets = assets,
                                familyName = AppFonts.JOST,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color.White,
                            ),
                        )
                        Text(
                            text = folderPath,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = AppFonts.familyStyle(
                                assets = assets,
                                familyName = AppFonts.JOST,
                                fontSize = 11.sp,
                                color = Color.Gray,
                            ),
                        )
                    }
                    Spacer(Modifier.width(AppSpacing.s8))
                    Text(
                        text = "${folderSongs.size} ${stringResource(R.string.songs)}",
                        style = AppFonts.familyStyle(
                            assets = assets,
                            familyName = AppFonts.JOST,
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.6f),
                        ),
                    )
                }
            }
        }
    }
}
