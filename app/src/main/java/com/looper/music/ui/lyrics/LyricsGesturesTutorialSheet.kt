package com.looper.music.ui.lyrics

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdsClick
import androidx.compose.material.icons.rounded.SwipeVertical
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.looper.music.ui.sheets.AppMenuActionRow
import com.looper.music.ui.sheets.AppMenuSheet

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LyricsGesturesTutorialSheet(
    accentColor: Color,
    onDismiss: () -> Unit,
) {
    AppMenuSheet(
        onDismissRequest = onDismiss,
        title = "Lyrics Gestures",
    ) {
        AppMenuActionRow(
            icon = Icons.Rounded.TouchApp,
            title = "Tap any line",
            subtitle = "Jump playback directly to that lyric timestamp and resume sync.",
            iconTint = accentColor,
            showChevron = false,
            onClick = {},
        )
        AppMenuActionRow(
            icon = Icons.Rounded.AdsClick,
            title = "Long-press a line",
            subtitle = "Enter multi-line selection to copy text or share a PNG lyric card.",
            iconTint = accentColor,
            showChevron = false,
            onClick = {},
        )
        AppMenuActionRow(
            icon = Icons.Rounded.SwipeVertical,
            title = "Scroll freely",
            subtitle = "Auto-scroll pauses while you browse; tap \"Resume sync\" to snap back.",
            iconTint = accentColor,
            showChevron = false,
            onClick = {},
        )
    }
}
