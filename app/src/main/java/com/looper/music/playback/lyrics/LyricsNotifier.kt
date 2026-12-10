package com.looper.music.playback.lyrics

import com.looper.music.core.defaults.AppDefaults
import com.looper.music.data.db.SongDao
import com.looper.music.data.db.SongEntity
import com.looper.music.playback.LrcParser
import com.looper.music.playback.LyricLine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

data class LyricsState(
    val rawLrc: String? = null,
    val isLoading: Boolean = false,
    val songId: Long? = null,
    val songPath: String? = null,
    val parsedLines: List<LyricLine> = emptyList(),
    val source: String? = null,
    val isSynced: Boolean = true,
    val songOffsetMs: Int = AppDefaults.DEFAULT_LYRICS_OFFSET_MS,
)

/**
 * A song's lyrics timing offset: its own when the user re-timed it, else
 * the app default.
 */
fun lyricsShiftMs(songMs: Int?): Int = songMs ?: AppDefaults.DEFAULT_LYRICS_OFFSET_MS

@Singleton
class LyricsManualScroll @Inject constructor() {
    private val _state = MutableStateFlow(false)
    val state: StateFlow<Boolean> = _state.asStateFlow()

    fun set(value: Boolean) {
        _state.value = value
    }
}

/**
 * Whether the currently active lyric line's row is within the lyrics
 * list's visible viewport right now.
 */
@Singleton
class LyricsActiveLineVisible @Inject constructor() {
    private val _state = MutableStateFlow(true)
    val state: StateFlow<Boolean> = _state.asStateFlow()

    fun set(value: Boolean) {
        _state.value = value
    }
}

@Singleton
class LyricsNotifier @Inject constructor(
    private val lyricsFetcher: LyricsFetcher,
    private val songDao: SongDao,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(LyricsState())
    val state: StateFlow<LyricsState> = _state.asStateFlow()

    private var shownSong: SongEntity? = null
    private var shownLrc: String? = null

    init {
        scope.launch {
            lyricsFetcher.backgroundUpgrades.collect { (_, upgraded) ->
                val current = shownSong ?: return@collect
                if (isCurrent(current) && upgraded.lrc != null) {
                    applyLrcToState(current, upgraded.lrc)
                }
            }
        }
    }

    fun fetchForSong(
        song: SongEntity,
        force: Boolean = false,
        includeInstrumental: Boolean = false,
    ) {
        scope.launch {
            fetchLyricsInternal(song, force = force, includeInstrumental = includeInstrumental)
        }
    }

    private suspend fun fetchLyricsInternal(
        song: SongEntity,
        force: Boolean = false,
        includeInstrumental: Boolean = false,
    ) {
        if (!force && isCurrent(song) && _state.value.rawLrc != null) return

        _state.value = LyricsState(
            isLoading = true,
            songId = song.id,
            songPath = song.path,
            rawLrc = null,
            parsedLines = emptyList(),
            source = null,
        )

        val fetched = lyricsFetcher.fetchForSong(song, includeInstrumental = includeInstrumental)
        if (isCurrent(song)) {
            applyLrcToState(song, fetched?.lrc)
        }
    }

    private fun isCurrent(song: SongEntity): Boolean {
        val current = _state.value
        return if (current.songPath != null) {
            current.songPath == song.path
        } else {
            current.songId != null && current.songId == song.id
        }
    }

    suspend fun findWordSynced(song: SongEntity): Boolean {
        _state.value = _state.value.copy(isLoading = true)
        val res = lyricsFetcher.findWordSynced(song)
        if (res?.lrc != null) {
            applyLrcToState(song, res.lrc)
            return true
        }
        _state.value = _state.value.copy(isLoading = false)
        return false
    }

    suspend fun findSynced(song: SongEntity): Boolean {
        _state.value = _state.value.copy(isLoading = true)
        val res = lyricsFetcher.findSynced(song)
        if (res?.lrc != null) {
            applyLrcToState(song, res.lrc)
            return true
        }
        _state.value = _state.value.copy(isLoading = false)
        return false
    }

    suspend fun fetchWithProvider(song: SongEntity, provider: String): String? {
        _state.value = _state.value.copy(isLoading = true)
        val res = lyricsFetcher.fetchWithProvider(
            title = song.title,
            artist = song.artist,
            album = song.album,
            durationSeconds = ((song.durationMs ?: 0L) / 1000L).toInt(),
            providerId = provider,
            videoId = song.videoId,
            filePath = song.path,
        )
        if (res?.lrc == null) {
            _state.value = _state.value.copy(isLoading = false)
            return null
        }
        applyLrcToState(song, res.lrc)
        return _state.value.source
    }

    suspend fun reportWrong(song: SongEntity): String? {
        val provider = _state.value.source
        if (!lyricsFetcher.isReportable(provider)) return null
        _state.value = _state.value.copy(isLoading = true)
        val res = lyricsFetcher.clearWrong(
            title = song.title,
            artist = song.artist,
            album = song.album,
            durationSeconds = ((song.durationMs ?: 0L) / 1000L).toInt(),
            videoId = song.videoId,
            providerId = provider,
            filePath = song.path,
        )
        if (!isCurrent(song)) return null
        val lrc = res?.lrc
        val found = lrc != null && !lrc.startsWith("[source:not_found]", ignoreCase = true)
        applyLrcToState(song, if (found) lrc else null)
        return if (found) _state.value.source else null
    }

    suspend fun applyCustomLyrics(song: SongEntity, rawContent: String) {
        _state.value = _state.value.copy(isLoading = true)
        val tagged = lyricsFetcher.saveUserEditedLyrics(
            title = song.title,
            artist = song.artist,
            rawLyrics = rawContent,
            filePath = song.path,
        )
        applyLrcToState(song, tagged)
    }

    suspend fun updateSongOffsetMs(song: SongEntity, value: Int) {
        val clamped = value.coerceIn(-5000, 5000)
        val offset: Int? = if (clamped == AppDefaults.DEFAULT_LYRICS_OFFSET_MS) null else clamped
        val updated = song.copy(lyricsOffsetMs = offset)
        songDao.updateLyrics(song.id, song.lyrics, offset)

        val shown = shownSong
        if (shown != null && shown.id == song.id && _state.value.songId == song.id) {
            shownSong = updated
            applyLrcToState(updated, shownLrc)
        }
    }

    private fun applyLrcToState(song: SongEntity, lrc: String?) {
        val source = LrcParser.extractSourceTag(lrc)
        val cleanLrc = LrcParser.stripSourceTag(lrc)

        shownSong = song
        shownLrc = lrc
        val lines = if (cleanLrc != null) LrcParser.parse(cleanLrc) else emptyList()

        _state.value = LyricsState(
            rawLrc = cleanLrc,
            isLoading = false,
            parsedLines = lines,
            source = source,
            isSynced = cleanLrc == null || LrcParser.isTimed(cleanLrc),
            songId = song.id,
            songPath = song.path,
            songOffsetMs = lyricsShiftMs(song.lyricsOffsetMs),
        )
    }
}
