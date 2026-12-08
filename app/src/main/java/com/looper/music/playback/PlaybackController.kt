package com.looper.music.playback

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.looper.music.PlayerWidgetProvider
import com.looper.music.core.defaults.RepeatMode
import com.looper.music.data.db.PlayEventDao
import com.looper.music.data.db.PlayEventEntity
import com.looper.music.data.db.SongDao
import com.looper.music.data.db.SongEntity
import com.looper.music.data.settings.SettingsRepository
import com.looper.music.features.online.OnlineTrack
import com.looper.music.features.online.StreamResolver
import com.looper.music.platform.AudioRouteEvent
import com.looper.music.platform.AudioRouteMonitor
import com.looper.music.playback.dsp.DspConfig
import com.looper.music.playback.dsp.EqualizerEngine
import com.looper.music.playback.lyrics.LyricsFetcher
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

data class PlaybackUiState(
    val currentSong: SongEntity? = null,
    val queue: List<SongEntity> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val isShuffle: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.Off,
    val lyrics: List<LyricLine> = emptyList(),
    val activeLyricIndex: Int = -1,
    val sleepTimerRemainingMs: Long? = null,
) {
    val shuffleEnabled: Boolean get() = isShuffle
}

@Singleton
class PlaybackController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val songDao: SongDao,
    private val playEventDao: PlayEventDao,
    private val settingsRepository: SettingsRepository,
    private val audioRouteMonitor: AudioRouteMonitor,
    val equalizerEngine: EqualizerEngine,
    private val lyricsFetcher: LyricsFetcher,
    private val streamResolver: StreamResolver,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var controller: MediaController? = null
    private var positionTickerJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var activePlayEventId: Long? = null
    private var lastTickWallMs: Long = 0L

    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    init {
        connectSession()
        observeAudioRoutes()
        PlaybackActionDispatcher.handler = { action ->
            when (action) {
                PlayerWidgetProvider.ACTION_PLAY_PAUSE -> togglePlayPause()
                PlayerWidgetProvider.ACTION_NEXT -> skipNext()
                PlayerWidgetProvider.ACTION_PREV -> skipPrevious()
                PlayerWidgetProvider.ACTION_SHUFFLE -> toggleShuffle()
                PlayerWidgetProvider.ACTION_REPEAT -> cycleRepeatMode()
            }
        }
    }

    private fun connectSession() {
        val token = SessionToken(context, ComponentName(context, LooperPlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener(
            {
                runCatching { future.get() }.onSuccess { mc ->
                    controller = mc
                    mc.addListener(playerListener)
                    scope.launch {
                        val settings = settingsRepository.settings.first()
                        mc.shuffleModeEnabled = settings.shuffle
                        mc.repeatMode = toMedia3Repeat(settings.repeatMode)
                        _state.update {
                            it.copy(
                                isShuffle = settings.shuffle,
                                repeatMode = settings.repeatMode,
                            )
                        }
                    }
                    startPositionTicker()
                }
            },
            ContextCompat.getMainExecutor(context),
        )
    }

    private fun observeAudioRoutes() {
        audioRouteMonitor.start()
        scope.launch {
            settingsRepository.settings.collect { settings ->
                audioRouteMonitor.resumeOnBluetoothConnect = settings.resumeOnBluetoothConnect
            }
        }
        scope.launch {
            audioRouteMonitor.events.collect { event ->
                when (event) {
                    AudioRouteEvent.BecomingNoisy -> pause()
                    AudioRouteEvent.BluetoothConnected -> play()
                    AudioRouteEvent.OutputDevicesChanged -> Unit
                }
            }
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            lastTickWallMs = System.currentTimeMillis()
            _state.update { it.copy(isPlaying = isPlaying) }
            pushWidgetState()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val buffering = playbackState == Player.STATE_BUFFERING
            _state.update { it.copy(isBuffering = buffering) }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val mc = controller ?: return
            val idx = mc.currentMediaItemIndex
            val song = _state.value.queue.getOrNull(idx)
            onTrackChanged(song, idx)
        }
    }

    fun playQueue(songs: List<SongEntity>, startIndex: Int = 0) {
        if (songs.isEmpty()) return
        val mc = controller ?: return
        val safeIndex = startIndex.coerceIn(0, songs.lastIndex)

        val mediaItems = songs.map { song ->
            val metadata = MediaMetadata.Builder()
                .setTitle(song.title)
                .setArtist(song.artist)
                .setAlbumTitle(song.album)
                .setArtworkUri(song.artPath?.let { Uri.fromFile(File(it)) })
                .build()
            MediaItem.Builder()
                .setMediaId(song.id.toString())
                .setUri(Uri.fromFile(File(song.path)))
                .setMediaMetadata(metadata)
                .build()
        }

        _state.update { it.copy(queue = songs, currentIndex = safeIndex) }
        mc.setMediaItems(mediaItems, safeIndex, 0L)
        mc.prepare()
        mc.play()
        onTrackChanged(songs[safeIndex], safeIndex)
    }

    fun play() {
        controller?.play()
    }

    fun pause() {
        controller?.pause()
    }

    fun togglePlayPause() {
        val mc = controller ?: return
        if (mc.isPlaying) mc.pause() else mc.play()
    }

    fun skipNext() {
        val mc = controller ?: return
        if (mc.hasNextMediaItem()) mc.seekToNextMediaItem()
    }

    fun skipPrevious() {
        val mc = controller ?: return
        if (mc.currentPosition > 3_000L) {
            mc.seekTo(0L)
        } else if (mc.hasPreviousMediaItem()) {
            mc.seekToPreviousMediaItem()
        } else {
            mc.seekTo(0L)
        }
    }

    fun seekTo(positionMs: Long) {
        controller?.seekTo(positionMs.coerceAtLeast(0L))
        _state.update { state ->
            val activeIdx = LrcParser.activeLineIndex(
                state.lyrics,
                positionMs,
                state.currentSong?.lyricsOffsetMs ?: 0,
            )
            state.copy(positionMs = positionMs, activeLyricIndex = activeIdx)
        }
    }

    fun toggleShuffle() {
        val next = !_state.value.isShuffle
        controller?.shuffleModeEnabled = next
        _state.update { it.copy(isShuffle = next) }
        scope.launch { settingsRepository.updateShuffle(next) }
    }

    fun cycleRepeatMode() {
        val next = when (_state.value.repeatMode) {
            RepeatMode.Off -> RepeatMode.All
            RepeatMode.All -> RepeatMode.One
            RepeatMode.One -> RepeatMode.Off
        }
        controller?.repeatMode = toMedia3Repeat(next)
        _state.update { it.copy(repeatMode = next) }
        scope.launch { settingsRepository.updateRepeatMode(next) }
    }

    fun startSleepTimer(minutes: Int) {
        sleepTimerJob?.cancel()
        if (minutes <= 0) {
            _state.update { it.copy(sleepTimerRemainingMs = null) }
            return
        }
        sleepTimerJob = scope.launch {
            var remaining = minutes * 60_000L
            while (remaining > 0L && isActive) {
                _state.update { it.copy(sleepTimerRemainingMs = remaining) }
                delay(1_000L)
                remaining -= 1_000L
            }
            _state.update { it.copy(sleepTimerRemainingMs = null) }
            pause()
        }
    }

    private fun onTrackChanged(song: SongEntity?, index: Int) {
        val parsedLyrics = song?.lyrics?.let(LrcParser::parse).orEmpty()
        _state.update {
            it.copy(
                currentSong = song,
                currentIndex = index,
                durationMs = song?.durationMs ?: 0L,
                positionMs = 0L,
                lyrics = parsedLyrics,
                activeLyricIndex = -1,
            )
        }
        pushWidgetState()

        if (song != null) {
            scope.launch(Dispatchers.IO) {
                val now = System.currentTimeMillis()
                songDao.recordPlayStart(song.id, now)
                activePlayEventId = playEventDao.insert(
                    PlayEventEntity(
                        songId = song.id,
                        songPath = song.path,
                        songTitle = song.title,
                        artist = song.artist,
                        album = song.album,
                        genre = song.genre,
                        durationMs = song.durationMs,
                        playedAt = now,
                    )
                )
                settingsRepository.updateLastPlayback(song.id, 0L)

                if (song.lyrics.isNullOrBlank()) {
                    val fetched = lyricsFetcher.fetchLyrics(
                        title = song.title,
                        artist = song.artist,
                        album = song.album,
                        durationSeconds = ((song.durationMs ?: 0L) / 1000L).toInt(),
                        videoId = song.videoId,
                    )
                    if (fetched?.lrc != null) {
                        songDao.update(song.copy(lyrics = fetched.lrc))
                        val parsed = LrcParser.parse(fetched.lrc)
                        _state.update { s ->
                            if (s.currentSong?.id == song.id) s.copy(lyrics = parsed) else s
                        }
                    }
                }
            }
        }
    }

    fun applyDspConfig(config: DspConfig) {
        equalizerEngine.apply(config)
    }

    fun playOnlineTrack(track: OnlineTrack) {
        val mc = controller ?: return
        scope.launch {
            val resolved = streamResolver.resolve(track.videoId) ?: return@launch
            val song = SongEntity(
                path = "yt:${track.videoId}",
                title = track.title,
                artist = track.artist,
                album = track.album,
                durationMs = track.durationSeconds * 1000L,
                artPath = track.thumbnailUrl,
                dateAdded = System.currentTimeMillis(),
                codec = if (resolved.mimeType.contains("opus", true)) "OPUS" else "AAC",
                bitrateKbps = resolved.bitrateBps / 1000,
            )
            val metadata = MediaMetadata.Builder()
                .setTitle(track.title)
                .setArtist(track.artist)
                .setAlbumTitle(track.album)
                .setArtworkUri(track.thumbnailUrl?.let { Uri.parse(it) })
                .build()
            val item = MediaItem.Builder()
                .setMediaId(song.path)
                .setUri(Uri.parse(resolved.url))
                .setMediaMetadata(metadata)
                .build()
            _state.update { it.copy(queue = listOf(song), currentIndex = 0) }
            mc.setMediaItem(item)
            mc.prepare()
            mc.play()
            onTrackChanged(song, 0)
        }
    }

    private fun startPositionTicker() {
        positionTickerJob?.cancel()
        lastTickWallMs = System.currentTimeMillis()
        positionTickerJob = scope.launch {
            while (isActive) {
                val mc = controller
                if (mc != null) {
                    val pos = mc.currentPosition.coerceAtLeast(0L)
                    val dur = mc.duration.takeIf { it > 0 } ?: (_state.value.currentSong?.durationMs ?: 0L)
                    val activeIdx = LrcParser.activeLineIndex(
                        _state.value.lyrics,
                        pos,
                        _state.value.currentSong?.lyricsOffsetMs ?: 0,
                    )
                    val prevLyricIdx = _state.value.activeLyricIndex
                    _state.update {
                        it.copy(
                            positionMs = pos,
                            durationMs = dur,
                            activeLyricIndex = activeIdx,
                        )
                    }

                    if (mc.isPlaying) {
                        val now = System.currentTimeMillis()
                        val delta = (now - lastTickWallMs).coerceIn(0L, 1_500L)
                        lastTickWallMs = now
                        val songId = _state.value.currentSong?.id
                        val eventId = activePlayEventId
                        if (songId != null && delta > 0L) {
                            launch(Dispatchers.IO) {
                                songDao.addListenedMs(songId, delta)
                                if (eventId != null) playEventDao.addListenedMs(eventId, delta)
                            }
                        }
                        if (activeIdx != prevLyricIdx) {
                            pushWidgetState()
                        }
                    } else {
                        lastTickWallMs = System.currentTimeMillis()
                    }
                }
                delay(250L)
            }
        }
    }

    private fun pushWidgetState() {
        val s = _state.value
        val activeLine = s.lyrics.getOrNull(s.activeLyricIndex)?.text.orEmpty()
        val nextLine = s.lyrics.getOrNull(s.activeLyricIndex + 1)?.text.orEmpty()
        scope.launch {
            val accent = settingsRepository.settings.first().accentColor
            PlayerWidgetProvider.pushStateAndUpdateAll(
                context = context,
                title = s.currentSong?.title,
                artist = s.currentSong?.artist,
                isPlaying = s.isPlaying,
                positionMs = s.positionMs,
                durationMs = s.durationMs,
                artPath = s.currentSong?.artPath,
                accentColor = accent,
                lyricLine = activeLine,
                nextLyricLine = nextLine,
            )
        }
    }

    private fun toMedia3Repeat(mode: RepeatMode): Int = when (mode) {
        RepeatMode.Off -> Player.REPEAT_MODE_OFF
        RepeatMode.All -> Player.REPEAT_MODE_ALL
        RepeatMode.One -> Player.REPEAT_MODE_ONE
    }
}
