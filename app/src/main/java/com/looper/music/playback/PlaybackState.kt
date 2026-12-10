package com.looper.music.playback

import com.looper.music.core.defaults.RepeatMode
import com.looper.music.data.db.SongEntity

/**
 * Result of a file-level action (e.g. deleting a song from disk + DB).
 * Mirrors `FileActionResult` from `playback_state.dart`.
 */
enum class FileActionResult {
    Success,
    DbOnly,
    Failure,
}

/**
 * Complete playback state model matching `PlaybackState` from `playback_state.dart`.
 */
data class PlaybackState(
    val currentSong: SongEntity? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val isShuffle: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.Off,
    val volume: Double = 1.0,
    val isScrubbing: Boolean = false,
    val queue: List<SongEntity> = emptyList(),
    val queueSourceKey: Int? = null,
    val isRestoredSession: Boolean = false,
    val isSleepTimerActive: Boolean = false,
    val sleepTimerDurationRemainingMs: Long? = null,
    val sleepTimerSongsRemaining: Int? = null,
    val sleepTimerDurationInitialMs: Long? = null,
    val sleepTimerSongsInitial: Int? = null,
    val isStreaming: Boolean = false,
    val isBuffering: Boolean = false,
    val bufferMs: Long = 0L,
)

/**
 * Identifies a set of songs regardless of their order (sorting a collection
 * or shuffling its queue keeps the same key).
 * Mirrors `collectionKey` from `playback_state.dart`.
 */
fun collectionKey(songs: Iterable<SongEntity>): Int {
    val list = songs.toList()
    var unorderedHash = 0
    for (song in list) {
        unorderedHash += song.path.hashCode()
    }
    return 31 * list.size + unorderedHash
}
