package com.looper.music.ui.lyrics

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.looper.music.playback.lyrics.TimedLyricLine
import com.looper.music.ui.lyrics.editor.LyricsEditorSheet

/**
 * 1:1 port of `LyricsEditorViewMode` (`lyrics_editor_bottom_sheet.dart`).
 */
enum class LyricsEditorViewMode {
    Simple,
    Advanced,
}

/**
 * 1:1 port of `LyricsEditorBottomSheet` (`lyrics_editor_bottom_sheet.dart`).
 */
@Composable
fun LyricsEditorBottomSheet(
    title: String,
    lines: List<TimedLyricLine>,
    currentOffsetMs: Long,
    currentPositionMs: Long,
    accentColor: Color,
    onOffsetChange: (Long) -> Unit,
    onSaveRawLrc: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    LyricsEditorSheet(
        title = title,
        lines = lines,
        currentOffsetMs = currentOffsetMs,
        currentPositionMs = currentPositionMs,
        accentColor = accentColor,
        onOffsetChange = onOffsetChange,
        onSaveRawLrc = onSaveRawLrc,
        onDismiss = onDismiss,
    )
}
