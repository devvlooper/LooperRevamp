package com.looper.music.ui.lyrics

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.looper.music.playback.LyricLine
import com.looper.music.playback.lyrics.TimedLyricLine
import com.looper.music.playback.lyrics.TimedSyllable
import com.looper.music.playback.lyrics.isInstrumentalText

/**
 * UI state for the lyrics screen: synced/plain lines, translation & romanization
 * toggles, in-lyrics search, multi-line selection, offset, and manual provider audition.
 */
@Stable
data class LyricsUiState(
    val lines: List<TimedLyricLine> = emptyList(),
    val activeIndex: Int = -1,
    val isSynced: Boolean = false,
    val isLoading: Boolean = false,
    val sourceTag: String? = null,
    val showTranslation: Boolean = false,
    val showRomanization: Boolean = false,
    val searchQuery: String = "",
    val isSearchOpen: Boolean = false,
    val isSelectionMode: Boolean = false,
    val selectedIndices: Set<Int> = emptySet(),
    val offsetMs: Long = 0L,
    val availableProviders: List<String> = emptyList(),
    val activeProvider: String? = null,
    val isAuditioningProvider: Boolean = false,
    val errorMessage: String? = null,
) {
    val matchingIndices: List<Int>
        get() {
            val q = searchQuery.trim()
            if (q.isEmpty()) return emptyList()
            return lines.mapIndexedNotNull { idx, line ->
                val hit = line.text.contains(q, ignoreCase = true) ||
                    (line.translation?.contains(q, ignoreCase = true) == true) ||
                    (line.romanization?.contains(q, ignoreCase = true) == true)
                if (hit) idx else null
            }
        }

    val selectedLines: List<TimedLyricLine>
        get() = selectedIndices.sorted().mapNotNull { lines.getOrNull(it) }

    val selectedText: String
        get() = selectedLines.joinToString("\n") { it.text }
}

@Stable
class LyricsStateHolder(
    initialState: LyricsUiState = LyricsUiState(),
) {
    var state by mutableStateOf(initialState)
        private set

    fun updateLines(
        lines: List<TimedLyricLine>,
        activeIndex: Int,
        isLoading: Boolean = false,
        sourceTag: String? = state.sourceTag,
    ) {
        val synced = lines.any { it.startMs > 0L || it.endMs > 0L }
        state = state.copy(
            lines = lines,
            activeIndex = activeIndex,
            isSynced = synced,
            isLoading = isLoading,
            sourceTag = sourceTag,
        )
    }

    fun updateFromPlaybackLines(
        lines: List<LyricLine>,
        activeIndex: Int,
        isLoading: Boolean = false,
    ) {
        val timed = lines.map { line ->
            TimedLyricLine(
                startMs = line.startMs,
                endMs = line.endMs,
                text = line.text,
                words = line.words.map { TimedSyllable(it.startMs, it.endMs, it.text) },
                background = line.backgroundWords.map { TimedSyllable(it.startMs, it.endMs, it.text) },
                isOppositeSide = line.isOppositeSide,
                isInstrumental = isInstrumentalText(line.text),
            )
        }
        updateLines(timed, activeIndex, isLoading)
    }

    fun toggleTranslation() {
        state = state.copy(showTranslation = !state.showTranslation)
    }

    fun setShowTranslation(show: Boolean) {
        state = state.copy(showTranslation = show)
    }

    fun toggleRomanization() {
        state = state.copy(showRomanization = !state.showRomanization)
    }

    fun setShowRomanization(show: Boolean) {
        state = state.copy(showRomanization = show)
    }

    fun toggleSearch() {
        val next = !state.isSearchOpen
        state = state.copy(
            isSearchOpen = next,
            searchQuery = if (next) state.searchQuery else "",
        )
    }

    fun setSearchQuery(query: String) {
        state = state.copy(searchQuery = query)
    }

    fun enterSelectionMode(initialIndex: Int? = null) {
        val initial = if (initialIndex != null && initialIndex in state.lines.indices) {
            setOf(initialIndex)
        } else {
            emptySet()
        }
        state = state.copy(
            isSelectionMode = true,
            selectedIndices = initial,
        )
    }

    fun toggleLineSelection(index: Int) {
        if (index !in state.lines.indices) return
        val next = state.selectedIndices.toMutableSet()
        if (!next.add(index)) {
            next.remove(index)
        }
        state = state.copy(
            isSelectionMode = next.isNotEmpty() || state.isSelectionMode,
            selectedIndices = next,
        )
    }

    fun selectConsecutiveRange() {
        if (state.selectedIndices.isEmpty()) return
        val min = state.selectedIndices.min()
        val max = state.selectedIndices.max()
        state = state.copy(selectedIndices = (min..max).toSet())
    }

    fun clearSelection() {
        state = state.copy(
            isSelectionMode = false,
            selectedIndices = emptySet(),
        )
    }

    fun setOffsetMs(offsetMs: Long) {
        state = state.copy(offsetMs = offsetMs)
    }

    fun setAvailableProviders(providers: List<String>, active: String? = state.activeProvider) {
        state = state.copy(
            availableProviders = providers,
            activeProvider = active,
        )
    }

    fun setAuditioningProvider(provider: String?, isAuditioning: Boolean) {
        state = state.copy(
            activeProvider = provider ?: state.activeProvider,
            isAuditioningProvider = isAuditioning,
        )
    }

    fun clearWrong() {
        state = state.copy(
            lines = emptyList(),
            activeIndex = -1,
            isSynced = false,
            activeProvider = null,
            errorMessage = null,
        )
    }
}

@Composable
fun rememberLyricsStateHolder(
    initialState: LyricsUiState = LyricsUiState(),
): LyricsStateHolder = remember { LyricsStateHolder(initialState) }
