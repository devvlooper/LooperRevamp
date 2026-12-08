package com.looper.music.data.scanner

import com.looper.music.data.db.SongEntity

private const val FALLBACK_DURATION_MS = 210_000L

/**
 * How many times [song] has been listened to all the way through, measured
 * from real listening time rather than from how often it was started: ten
 * 5-second skips of a 3-minute song come to about 0.3, three full listens
 * to 3.0.
 */
fun songFullPlays(song: SongEntity): Double {
    val durationMs = song.durationMs?.takeIf { it > 0L } ?: FALLBACK_DURATION_MS
    return song.totalListenedMs.toDouble() / durationMs.toDouble()
}

/**
 * Orders songs by [songFullPlays], most first; ties go to the song started
 * more often, then to the more recently played one.
 */
fun compareByFullPlays(a: SongEntity, b: SongEntity): Int {
    val byFull = songFullPlays(b).compareTo(songFullPlays(a))
    if (byFull != 0) return byFull
    val byPlays = b.playCount.compareTo(a.playCount)
    if (byPlays != 0) return byPlays
    return (b.lastPlayed ?: 0L).compareTo(a.lastPlayed ?: 0L)
}

val FULL_PLAYS_COMPARATOR: Comparator<SongEntity> = Comparator(::compareByFullPlays)
