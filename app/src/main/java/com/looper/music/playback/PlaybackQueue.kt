package com.looper.music.playback

import com.looper.music.core.defaults.RepeatMode
import com.looper.music.data.db.SongEntity
import kotlin.random.Random

data class RestoredQueueResult(
    val queue: List<SongEntity>,
    val currentIndex: Int,
    val currentSong: SongEntity?,
    val positionMs: Long,
    val queueSourceKey: Int?,
)

/**
 * Pure, testable queue state machine mirroring `playback_notifier.dart`
 * queue operations, shuffle/unshuffle preservation, reorder/move with rotation,
 * remove, and cold-start queue + position restore.
 */
class PlaybackQueue(
    private val random: Random = Random.Default,
) {
    private val _playlist = mutableListOf<SongEntity>()
    private val _originalPlaylist = mutableListOf<SongEntity>()

    var currentIndex: Int = -1
        private set
    var isShuffle: Boolean = false
        private set
    var repeatMode: RepeatMode = RepeatMode.Off
        private set
    var manualQueueCount: Int = 0
        private set
    var soloQueue: Boolean = false
        private set

    val queue: List<SongEntity> get() = _playlist.toList()
    val originalQueue: List<SongEntity> get() = _originalPlaylist.toList()
    val currentSong: SongEntity? get() = _playlist.getOrNull(currentIndex)
    val size: Int get() = _playlist.size
    val isEmpty: Boolean get() = _playlist.isEmpty()

    fun setQueue(
        songs: List<SongEntity>,
        startIndex: Int = 0,
        shuffle: Boolean = isShuffle,
    ) {
        soloQueue = false
        manualQueueCount = 0
        _playlist.clear()
        _originalPlaylist.clear()
        if (songs.isEmpty()) {
            currentIndex = -1
            isShuffle = shuffle
            return
        }
        val safeIdx = startIndex.coerceIn(0, songs.lastIndex)
        _originalPlaylist.addAll(songs)
        if (shuffle) {
            val selected = songs[safeIdx]
            val remaining = songs.toMutableList().apply { removeAt(safeIdx) }
            remaining.shuffle(random)
            _playlist.add(selected)
            _playlist.addAll(remaining)
            currentIndex = 0
        } else {
            _playlist.addAll(songs)
            currentIndex = safeIdx
        }
        isShuffle = shuffle
    }

    fun setCurrentIndex(index: Int) {
        if (index in _playlist.indices) {
            val endOfManual = currentIndex + manualQueueCount
            manualQueueCount = if (index < endOfManual) endOfManual - index else 0
            currentIndex = index
        }
    }

    fun toggleShuffle(forceState: Boolean? = null): Boolean {
        val newState = forceState ?: !isShuffle
        if (newState == isShuffle) return newState
        isShuffle = newState

        if (_playlist.isEmpty() || currentIndex !in _playlist.indices) {
            currentIndex = if (_playlist.isEmpty()) -1 else 0
            return newState
        }

        val current = _playlist[currentIndex]
        if (newState) {
            val played = _playlist.subList(0, currentIndex).toList()
            val remaining = _originalPlaylist.toMutableList()
            for (song in played) {
                val idx = remaining.indexOfFirst { it.path == song.path }
                if (idx != -1) remaining.removeAt(idx)
            }
            val curIdx = remaining.indexOfFirst { it.path == current.path }
            if (curIdx != -1) remaining.removeAt(curIdx)
            remaining.shuffle(random)

            _playlist.clear()
            _playlist.addAll(played)
            _playlist.add(current)
            _playlist.addAll(remaining)
            currentIndex = played.size
        } else {
            var newIndex = _originalPlaylist.indexOfFirst { it.path == current.path }
            if (newIndex == -1) {
                newIndex = currentIndex.coerceIn(0, _originalPlaylist.lastIndex.coerceAtLeast(0))
            }
            _playlist.clear()
            _playlist.addAll(_originalPlaylist)
            currentIndex = if (_playlist.isEmpty()) -1 else newIndex
        }
        return newState
    }

    fun cycleRepeatMode(): RepeatMode {
        val values = RepeatMode.entries
        repeatMode = values[(repeatMode.ordinal + 1) % values.size]
        return repeatMode
    }

    fun setRepeatMode(mode: RepeatMode) {
        repeatMode = mode
    }

    fun addToQueue(song: SongEntity) {
        val startSearchIndex = currentIndex + manualQueueCount
        for (i in _playlist.lastIndex downTo (startSearchIndex + 1).coerceAtLeast(0)) {
            if (_playlist[i].path == song.path) {
                _playlist.removeAt(i)
            }
        }
        _originalPlaylist.removeAll { it.path == song.path }

        if (isShuffle) {
            val minIndex = (currentIndex + 1).coerceAtLeast(0)
            val maxIndex = _playlist.size
            val insertIndex = if (minIndex >= maxIndex) {
                maxIndex
            } else {
                minIndex + random.nextInt(maxIndex - minIndex + 1)
            }
            _playlist.add(insertIndex.coerceIn(0, _playlist.size), song)
            _originalPlaylist.add(song)
        } else {
            val insertIndex = (currentIndex + 1 + manualQueueCount).coerceIn(0, _playlist.size)
            _playlist.add(insertIndex, song)

            val refSongIdx = currentIndex + manualQueueCount
            val refSong = _playlist.getOrNull(refSongIdx)
            val origIdx = if (refSong != null) {
                _originalPlaylist.indexOfFirst { it.path == refSong.path }
            } else {
                -1
            }
            if (origIdx != -1) {
                _originalPlaylist.add((origIdx + 1).coerceAtMost(_originalPlaylist.size), song)
            } else {
                _originalPlaylist.add(song)
            }
        }
        manualQueueCount++
    }

    fun toggleInQueue(song: SongEntity): Boolean {
        val start = (currentIndex + 1).coerceAtLeast(0)
        val at = (start.._playlist.lastIndex).firstOrNull { _playlist[it].path == song.path } ?: -1
        return if (at == -1) {
            addToQueue(song)
            true
        } else {
            removeFromQueue(at)
            false
        }
    }

    fun addNext(song: SongEntity) {
        for (i in _playlist.lastIndex downTo (currentIndex + 1).coerceAtLeast(0)) {
            if (_playlist[i].path == song.path) {
                _playlist.removeAt(i)
                if (i <= currentIndex + manualQueueCount && manualQueueCount > 0) {
                    manualQueueCount--
                }
            }
        }
        _originalPlaylist.removeAll { it.path == song.path }

        val insertIndex = (currentIndex + 1).coerceIn(0, _playlist.size)
        _playlist.add(insertIndex, song)

        val current = currentSong
        if (current != null) {
            val origIdx = _originalPlaylist.indexOfFirst { it.path == current.path }
            if (origIdx != -1) {
                _originalPlaylist.add((origIdx + 1).coerceAtMost(_originalPlaylist.size), song)
            } else {
                _originalPlaylist.add(song)
            }
        } else {
            _originalPlaylist.add(song)
        }
        manualQueueCount++
    }

    fun moveItem(
        oldIndex: Int,
        newIndex: Int,
        rotationSongPath: String? = currentSong?.path,
    ) {
        if (_playlist.isEmpty() || oldIndex !in _playlist.indices) return
        val clampedNew = newIndex.coerceIn(0, _playlist.size)

        val rotationIdx = if (rotationSongPath != null) {
            _playlist.indexOfFirst { it.path == rotationSongPath }
        } else {
            -1
        }

        val currentPath = currentSong?.path

        if (rotationIdx == -1) {
            var target = clampedNew
            if (target > oldIndex) target -= 1
            target = target.coerceIn(0, _playlist.lastIndex)
            val song = _playlist.removeAt(oldIndex)
            _playlist.add(target, song)
        } else {
            val displayed = (_playlist.subList(rotationIdx, _playlist.size) +
                _playlist.subList(0, rotationIdx)).toMutableList()
            var target = clampedNew
            if (target > oldIndex) target -= 1
            target = target.coerceIn(0, displayed.lastIndex)
            val song = displayed.removeAt(oldIndex)
            displayed.add(target, song)

            val n = displayed.size
            val k = (n - rotationIdx) % n
            _playlist.clear()
            _playlist.addAll(displayed.subList(k, n))
            _playlist.addAll(displayed.subList(0, k))
        }

        if (currentPath != null) {
            val updatedIdx = _playlist.indexOfFirst { it.path == currentPath }
            if (updatedIdx != -1) currentIndex = updatedIdx
        }

        if (!isShuffle) {
            _originalPlaylist.clear()
            _originalPlaylist.addAll(_playlist)
        } else if (currentIndex in _playlist.indices) {
            val played = _playlist.subList(0, currentIndex).toList()
            val cur = _playlist[currentIndex]
            val unplayed = _playlist.subList(currentIndex + 1, _playlist.size).toList()
            _originalPlaylist.clear()
            _originalPlaylist.addAll(played)
            _originalPlaylist.add(cur)
            _originalPlaylist.addAll(unplayed)
        }
    }

    fun removeFromQueue(index: Int): SongEntity? {
        if (index !in _playlist.indices) return null
        val removingCurrent = index == currentIndex
        val currentPath = currentSong?.path
        val endOfManual = currentIndex + manualQueueCount
        if (index > currentIndex && index <= endOfManual && manualQueueCount > 0) {
            manualQueueCount--
        }

        val removed = _playlist.removeAt(index)
        val origIdx = _originalPlaylist.indexOfFirst { it.path == removed.path }
        if (origIdx != -1) _originalPlaylist.removeAt(origIdx)

        currentIndex = when {
            _playlist.isEmpty() -> -1
            removingCurrent -> index.coerceIn(0, _playlist.lastIndex)
            currentPath != null -> _playlist.indexOfFirst { it.path == currentPath }
                .let { if (it != -1) it else currentIndex.coerceIn(0, _playlist.lastIndex) }
            else -> currentIndex.coerceIn(0, _playlist.lastIndex)
        }
        return removed
    }

    fun shuffleUpcomingQueue(rotationSongPath: String? = currentSong?.path) {
        if (_playlist.size <= 1) return
        val currentPath = currentSong?.path
        val rotationIdx = if (rotationSongPath != null) {
            _playlist.indexOfFirst { it.path == rotationSongPath }
        } else {
            -1
        }

        if (rotationIdx == -1) {
            if (currentIndex < 0 || currentIndex >= _playlist.lastIndex) return
            val past = _playlist.subList(0, currentIndex + 1).toList()
            val upcoming = _playlist.subList(currentIndex + 1, _playlist.size).toMutableList()
            if (upcoming.size <= 1) return
            upcoming.shuffle(random)
            _playlist.clear()
            _playlist.addAll(past)
            _playlist.addAll(upcoming)
        } else {
            val displayed = (_playlist.subList(rotationIdx, _playlist.size) +
                _playlist.subList(0, rotationIdx))
            if (displayed.size <= 2) return
            val first = displayed[0]
            val upcoming = displayed.subList(1, displayed.size).toMutableList()
            upcoming.shuffle(random)
            val shuffledDisplayed = listOf(first) + upcoming
            val n = shuffledDisplayed.size
            val k = (n - rotationIdx) % n
            _playlist.clear()
            _playlist.addAll(shuffledDisplayed.subList(k, n))
            _playlist.addAll(shuffledDisplayed.subList(0, k))
        }

        if (!isShuffle) {
            _originalPlaylist.clear()
            _originalPlaylist.addAll(_playlist)
        }
        if (currentPath != null) {
            val updatedIdx = _playlist.indexOfFirst { it.path == currentPath }
            if (updatedIdx != -1) currentIndex = updatedIdx
        }
    }

    fun clearUpNext() {
        val current = currentSong
        if (current == null) {
            clearQueue()
            return
        }
        soloQueue = true
        _playlist.clear()
        _playlist.add(current)
        _originalPlaylist.clear()
        _originalPlaylist.add(current)
        currentIndex = 0
        manualQueueCount = 0
    }

    fun clearQueue() {
        soloQueue = false
        _playlist.clear()
        _originalPlaylist.clear()
        currentIndex = -1
        manualQueueCount = 0
    }

    fun nextIndex(isManual: Boolean = true): Int? {
        if (_playlist.isEmpty()) return null
        if (!isManual && repeatMode == RepeatMode.One) return currentIndex
        val next = currentIndex + 1
        return when {
            next in _playlist.indices -> next
            repeatMode == RepeatMode.All -> 0
            else -> null
        }
    }

    fun previousIndex(): Int? {
        if (_playlist.isEmpty()) return null
        val prev = currentIndex - 1
        return when {
            prev in _playlist.indices -> prev
            repeatMode == RepeatMode.All -> _playlist.lastIndex
            else -> null
        }
    }

    fun restoreSavedQueue(
        savedSongIds: List<Long>,
        savedIndex: Int,
        lastPlayedSongId: Long?,
        lastPositionMs: Long,
        lookupSong: (Long) -> SongEntity?,
    ): RestoredQueueResult? {
        val loaded = mutableListOf<SongEntity>()
        var targetIndex = 0
        if (savedSongIds.isNotEmpty()) {
            for (id in savedSongIds) {
                lookupSong(id)?.let { loaded += it }
            }
            if (savedIndex in loaded.indices) {
                targetIndex = savedIndex
            }
        } else if (lastPlayedSongId != null) {
            lookupSong(lastPlayedSongId)?.let { loaded += it }
        }

        if (loaded.isEmpty()) return null

        soloQueue = false
        manualQueueCount = 0
        _playlist.clear()
        _playlist.addAll(loaded)
        _originalPlaylist.clear()
        _originalPlaylist.addAll(loaded)
        currentIndex = targetIndex

        val song = _playlist[currentIndex]
        val clampedPos = lastPositionMs.coerceAtLeast(0L).let { pos ->
            val dur = song.durationMs ?: 0L
            if (dur > 0L) pos.coerceAtMost(dur) else pos
        }
        return RestoredQueueResult(
            queue = _playlist.toList(),
            currentIndex = currentIndex,
            currentSong = song,
            positionMs = clampedPos,
            queueSourceKey = collectionKey(loaded),
        )
    }
}
