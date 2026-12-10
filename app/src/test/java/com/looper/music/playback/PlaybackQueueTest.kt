package com.looper.music.playback

import com.looper.music.core.defaults.RepeatMode
import com.looper.music.data.db.SongEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class PlaybackQueueTest {

    private fun song(id: Long, durationMs: Long = 180_000L) = SongEntity(
        id = id,
        path = "/music/song_$id.flac",
        title = "Song $id",
        artist = "Artist $id",
        album = "Album",
        durationMs = durationMs,
        dateAdded = 1_000L + id,
    )

    @Test
    fun `toggleShuffle preserves played songs and current track then restores original order`() {
        val songs = (1L..5L).map { song(it) }
        val q = PlaybackQueue(Random(42))
        q.setQueue(songs, startIndex = 2, shuffle = false)

        assertEquals(2, q.currentIndex)
        assertEquals(3L, q.currentSong?.id)

        // Enable shuffle: played [1, 2] and current [3] stay at indices 0..2
        assertTrue(q.toggleShuffle())
        assertTrue(q.isShuffle)
        assertEquals(2, q.currentIndex)
        assertEquals(listOf(1L, 2L, 3L), q.queue.take(3).map { it.id })
        assertEquals(setOf(1L, 2L, 3L, 4L, 5L), q.queue.map { it.id }.toSet())

        // Disable shuffle: restores original order and keeps current song active
        assertFalse(q.toggleShuffle())
        assertFalse(q.isShuffle)
        assertEquals(listOf(1L, 2L, 3L, 4L, 5L), q.queue.map { it.id })
        assertEquals(2, q.currentIndex)
        assertEquals(3L, q.currentSong?.id)
    }

    @Test
    fun `cycleRepeatMode cycles Off All One Off and nextIndex respects repeat mode`() {
        val songs = (1L..3L).map { song(it) }
        val q = PlaybackQueue(Random(1))
        q.setQueue(songs, startIndex = 2, shuffle = false)

        assertEquals(RepeatMode.Off, q.repeatMode)
        assertNull(q.nextIndex(isManual = false))
        assertNull(q.nextIndex(isManual = true))

        assertEquals(RepeatMode.All, q.cycleRepeatMode())
        assertEquals(0, q.nextIndex(isManual = false))
        assertEquals(0, q.nextIndex(isManual = true))

        assertEquals(RepeatMode.One, q.cycleRepeatMode())
        assertEquals(2, q.nextIndex(isManual = false))
        assertNull(q.nextIndex(isManual = true))

        assertEquals(RepeatMode.Off, q.cycleRepeatMode())
        assertNull(q.nextIndex(isManual = false))
    }

    @Test
    fun `moveItem reorders standard queue and updates currentIndex`() {
        val songs = (1L..4L).map { song(it) }
        val q = PlaybackQueue(Random(1))
        q.setQueue(songs, startIndex = 1, shuffle = false) // current = song 2

        // Move song 4 (index 3) before song 2 (index 1)
        q.moveItem(oldIndex = 3, newIndex = 1, rotationSongPath = null)

        assertEquals(listOf(1L, 4L, 2L, 3L), q.queue.map { it.id })
        assertEquals(2, q.currentIndex)
        assertEquals(2L, q.currentSong?.id)
    }

    @Test
    fun `moveItem with rotationSongPath reorders rotated display list and maps back`() {
        val songs = (1L..4L).map { song(it) }
        val q = PlaybackQueue(Random(1))
        q.setQueue(songs, startIndex = 1, shuffle = false) // current = song 2 at index 1

        // Displayed list rotated around song 2: [2, 3, 4, 1]
        // Move index 3 (song 1) to index 1 in displayed list -> [2, 1, 3, 4]
        // Rotated back so song 2 stays at index 1: [4, 2, 1, 3]
        q.moveItem(oldIndex = 3, newIndex = 1, rotationSongPath = songs[1].path)

        assertEquals(listOf(4L, 2L, 1L, 3L), q.queue.map { it.id })
        assertEquals(1, q.currentIndex)
        assertEquals(2L, q.currentSong?.id)
    }

    @Test
    fun `removeFromQueue updates queue and currentIndex accurately`() {
        val songs = (1L..4L).map { song(it) }
        val q = PlaybackQueue(Random(1))
        q.setQueue(songs, startIndex = 2, shuffle = false) // current = song 3

        // Remove song before current (index 0)
        val removed0 = q.removeFromQueue(0)
        assertEquals(1L, removed0?.id)
        assertEquals(listOf(2L, 3L, 4L), q.queue.map { it.id })
        assertEquals(1, q.currentIndex)
        assertEquals(3L, q.currentSong?.id)

        // Remove current song (index 1 -> song 3)
        val removedCurrent = q.removeFromQueue(1)
        assertEquals(3L, removedCurrent?.id)
        assertEquals(listOf(2L, 4L), q.queue.map { it.id })
        assertEquals(1, q.currentIndex)
        assertEquals(4L, q.currentSong?.id)

        // Remove last remaining songs
        q.removeFromQueue(1)
        q.removeFromQueue(0)
        assertTrue(q.isEmpty)
        assertEquals(-1, q.currentIndex)
        assertNull(q.currentSong)
    }

    @Test
    fun `addNext addToQueue and toggleInQueue manage manual queue order`() {
        val songs = (1L..3L).map { song(it) }
        val extra1 = song(10L)
        val extra2 = song(11L)
        val q = PlaybackQueue(Random(1))
        q.setQueue(songs, startIndex = 0, shuffle = false) // [1, 2, 3]

        q.addNext(extra1) // [1, 10, 2, 3]
        q.addToQueue(extra2) // [1, 10, 11, 2, 3]
        assertEquals(listOf(1L, 10L, 11L, 2L, 3L), q.queue.map { it.id })

        // toggleInQueue removes already-queued upcoming song
        assertFalse(q.toggleInQueue(extra1))
        assertEquals(listOf(1L, 11L, 2L, 3L), q.queue.map { it.id })

        // toggleInQueue re-adds when absent
        assertTrue(q.toggleInQueue(extra1))
        assertEquals(listOf(1L, 11L, 10L, 2L, 3L), q.queue.map { it.id })
    }

    @Test
    fun `restoreSavedQueue restores lastQueueSongIds lastQueueIndex and clamps lastPositionMs`() {
        val db = mapOf(
            10L to song(10L, durationMs = 200_000L),
            20L to song(20L, durationMs = 150_000L),
            30L to song(30L, durationMs = 120_000L),
        )
        val q = PlaybackQueue(Random(1))

        val restored = q.restoreSavedQueue(
            savedSongIds = listOf(10L, 20L, 30L),
            savedIndex = 1,
            lastPlayedSongId = 10L,
            lastPositionMs = 45_500L,
            lookupSong = { db[it] },
        )

        assertNotNull(restored)
        assertEquals(listOf(10L, 20L, 30L), restored!!.queue.map { it.id })
        assertEquals(1, restored.currentIndex)
        assertEquals(20L, restored.currentSong?.id)
        assertEquals(45_500L, restored.positionMs)
        assertEquals(collectionKey(db.values), restored.queueSourceKey)
    }

    @Test
    fun `restoreSavedQueue clamps position to song duration and handles missing IDs`() {
        val db = mapOf(
            10L to song(10L, durationMs = 90_000L),
            30L to song(30L, durationMs = 120_000L),
        )
        val q = PlaybackQueue(Random(1))

        // ID 20 missing, savedIndex 5 out of bounds -> falls back to index 0, clamps pos to 90_000L
        val restored = q.restoreSavedQueue(
            savedSongIds = listOf(10L, 20L, 30L),
            savedIndex = 5,
            lastPlayedSongId = null,
            lastPositionMs = 140_000L,
            lookupSong = { db[it] },
        )

        assertNotNull(restored)
        assertEquals(listOf(10L, 30L), restored!!.queue.map { it.id })
        assertEquals(0, restored.currentIndex)
        assertEquals(10L, restored.currentSong?.id)
        assertEquals(90_000L, restored.positionMs)
    }

    @Test
    fun `restoreSavedQueue falls back to lastPlayedSongId when lastQueueSongIds is empty`() {
        val db = mapOf(99L to song(99L, durationMs = 240_000L))
        val q = PlaybackQueue(Random(1))

        val restored = q.restoreSavedQueue(
            savedSongIds = emptyList(),
            savedIndex = -1,
            lastPlayedSongId = 99L,
            lastPositionMs = 12_345L,
            lookupSong = { db[it] },
        )

        assertNotNull(restored)
        assertEquals(listOf(99L), restored!!.queue.map { it.id })
        assertEquals(0, restored.currentIndex)
        assertEquals(99L, restored.currentSong?.id)
        assertEquals(12_345L, restored.positionMs)
    }

    @Test
    fun `clearUpNext keeps only current song and clearQueue empties everything`() {
        val songs = (1L..3L).map { song(it) }
        val q = PlaybackQueue(Random(1))
        q.setQueue(songs, startIndex = 1, shuffle = false)

        q.clearUpNext()
        assertTrue(q.soloQueue)
        assertEquals(listOf(2L), q.queue.map { it.id })
        assertEquals(0, q.currentIndex)

        q.clearQueue()
        assertFalse(q.soloQueue)
        assertTrue(q.isEmpty)
        assertEquals(-1, q.currentIndex)
        assertNull(q.currentSong)
    }
}
