package com.looper.music.ui.player

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DoubleArrow
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Swipe
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import com.looper.music.ui.sheets.AppMenuActionRow
import com.looper.music.ui.sheets.AppMenuSheet

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GesturesTutorialSheet(
    onDismiss: () -> Unit,
) {
    AppMenuSheet(
        onDismissRequest = onDismiss,
        title = "Artwork Gestures",
    ) {
        AppMenuActionRow(Icons.Rounded.Swipe, "Swipe Left / Right", "Skip to next or previous track", showChevron = false, onClick = {})
        AppMenuActionRow(Icons.Rounded.DoubleArrow, "Double-Tap Left / Right", "Seek -10s or +10s", showChevron = false, onClick = {})
        AppMenuActionRow(Icons.Rounded.TouchApp, "Single Tap", "Open or toggle lyrics", showChevron = false, onClick = {})
        AppMenuActionRow(Icons.Rounded.Palette, "Hold 3 Seconds", "Open live Player Style Picker", showChevron = false, onClick = {})
    }
}
