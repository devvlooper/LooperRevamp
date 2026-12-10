package com.looper.music.playback.lyrics

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * A contiguous range of lyric-line indices the user has picked to share.
 * Null bounds mean no selection is active.
 */
data class LyricsSelectionState(
    val anchorIndex: Int? = null,
    val startIndex: Int? = null,
    val endIndex: Int? = null,
) {
    val isActive: Boolean get() = startIndex != null && endIndex != null

    val count: Int get() = if (isActive) (endIndex!! - startIndex!! + 1) else 0

    fun contains(index: Int): Boolean =
        isActive && index >= startIndex!! && index <= endIndex!!
}

/**
 * Drives the "select lyric lines to share" flow on the Lyrics screen.
 * Long-pressing a line starts a selection anchored at that line; tapping
 * another line while a selection is active extends (or shrinks) the range
 * towards it, capped at [MAX_LINES] so the resulting share card stays legible.
 */
@Singleton
class LyricsSelection @Inject constructor() {
    private val _state = MutableStateFlow(LyricsSelectionState())
    val state: StateFlow<LyricsSelectionState> = _state.asStateFlow()

    fun startSelection(index: Int) {
        _state.value = LyricsSelectionState(
            anchorIndex = index,
            startIndex = index,
            endIndex = index,
        )
    }

    fun extendTo(index: Int) {
        val current = _state.value
        if (!current.isActive) {
            startSelection(index)
            return
        }
        val anchor = current.anchorIndex ?: return

        // Tapping the sole selected (anchor) line again deselects it.
        if (current.count == 1 && index == anchor) {
            clear()
            return
        }

        var newStart = minOf(index, anchor)
        var newEnd = maxOf(index, anchor)
        if (newEnd - newStart + 1 > MAX_LINES) {
            if (index < anchor) {
                newStart = anchor - (MAX_LINES - 1)
            } else {
                newEnd = anchor + (MAX_LINES - 1)
            }
        }
        _state.value = LyricsSelectionState(
            anchorIndex = anchor,
            startIndex = newStart,
            endIndex = newEnd,
        )
    }

    fun clear() {
        _state.value = LyricsSelectionState()
    }

    companion object {
        const val MAX_LINES = 6
    }
}
