package com.looper.music.playback.lyrics

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Tracks the current search query specifically for lyrics highlighting and scrolling.
 */
@Singleton
class LyricsSearchQuery @Inject constructor() {
    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    fun set(value: String) {
        _query.value = value
    }

    fun clear() {
        _query.value = ""
    }
}
