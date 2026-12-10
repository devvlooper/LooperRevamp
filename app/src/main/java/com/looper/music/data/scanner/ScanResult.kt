package com.looper.music.data.scanner

/**
 * Summary of a directory or library scan pass, matching Flutter's `ScanResult`.
 */
data class ScanResult(
    val songsCount: Int,
    val musicFolders: Set<String> = emptySet(),
)
