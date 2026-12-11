package com.looper.music.playback

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.HttpDataSource
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.looper.music.PlayerWidgetProvider
import com.looper.music.core.defaults.RepeatMode
import com.looper.music.data.db.PlayEventDao
import com.looper.music.data.db.PlayEventEntity
import com.looper.music.data.db.SongDao
import com.looper.music.data.db.SongEntity
import com.looper.music.data.settings.SettingsRepository
import com.looper.music.features.online.OnlineApi
import com.looper.music.features.online.OnlinePlayback
import com.looper.music.features.online.OnlineSong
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
import kotlinx.coroutines.withContext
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
    val sleepTimerSongsRemaining: Int? = null,
    val isRestoredSession: Boolean = false,
    val isStreaming: Boolean = false,
    val queueSourceKey: Int? = null,
    val errorMessage: String? = null,
) {
    val shuffleEnabled: Boolean get() = isShuffle
}

typealias Playback = PlaybackController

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
    private val onlinePlayback: OnlinePlayback,
    private val onlineApi: OnlineApi,
    private val audioService: AudioService,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val playbackQueue = PlaybackQueue()
    private var controller: MediaController? = null
    private var positionTickerJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var radioJob: Job? = null
    private var bufferingDebounceJob: Job? = null
    private var activePlayEventId: Long? = null
    private var lastTickWallMs: Long = 0L
    private var lastProgressSaveWallMs: Long = 0L
    private var lastBecomingNoisyWallMs: Long? = null
    private var retriedVideoId: String? = null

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
                        playbackQueue.setRepeatMode(settings.repeatMode)
                        mc.shuffleModeEnabled = settings.shuffle
                        mc.repeatMode = toMedia3Repeat(settings.repeatMode)
                        mc.volume = settings.volume * settings.volume
                        _state.update {
                            it.copy(
                                isShuffle = settings.shuffle,
                                repeatMode = settings.repeatMode,
                            )
                        }
                        restoreSavedSession(mc, settings)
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
                    AudioRouteEvent.BecomingNoisy -> {
                        lastBecomingNoisyWallMs = System.currentTimeMillis()
                        pause()
                    }
                    AudioRouteEvent.BluetoothConnected -> {
                        val noisyAt = lastBecomingNoisyWallMs
                        if (noisyAt != null &&
                            System.currentTimeMillis() - noisyAt <= BECOMING_NOISY_RESUME_WINDOW_MS
                        ) {
                            lastBecomingNoisyWallMs = null
                            play()
                        } else if (noisyAt == null) {
                            play()
                        }
                    }
                    AudioRouteEvent.OutputDevicesChanged -> {
                        delay(AudioService.AUDIO_ROUTE_SETTLE_DELAY_MS)
                        equalizerEngine.applyDeviceProfile()
                    }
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
            bufferingDebounceJob?.cancel()
            if (buffering) {
                bufferingDebounceJob = scope.launch {
                    delay(BUFFERING_DEBOUNCE_MS)
                    _state.update { it.copy(isBuffering = true) }
                }
            } else {
                _state.update { it.copy(isBuffering = false) }
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val mc = controller ?: return
            val idx = mc.currentMediaItemIndex
            val song = _state.value.queue.getOrNull(idx)
            retriedVideoId = null
            onTrackChanged(song, idx)
        }

        override fun onPlayerError(error: PlaybackException) {
            Log.e("PlaybackController", "Player error: ${error.errorCodeName}", error)
            val current = _state.value.currentSong
            val vid = current?.videoId
            val cause = error.cause
            val is403 = cause is HttpDataSource.InvalidResponseCodeException && cause.responseCode == 403
            if (current != null && vid != null && is403 && retriedVideoId != vid) {
                retriedVideoId = vid
                scope.launch {
                    val lastUrl = onlinePlayback.sourceOf(vid)?.path.orEmpty()
                    streamResolver.onForbidden(vid, lastUrl)
                    val idx = _state.value.currentIndex.coerceAtLeast(0)
                    val mc = controller ?: return@launch
                    runCatching {
                        val source = withContext(Dispatchers.IO) { onlinePlayback.sourceFor(current) }
                        val item = toMediaItem(current, resolvedPath = source.path)
                        mc.replaceMediaItem(idx, item)
                        mc.prepare()
                        mc.play()
                    }.onFailure { t ->
                        _state.update {
                            it.copy(
                                isBuffering = false,
                                errorMessage = t.message ?: "Stream unavailable (403)",
                            )
                        }
                    }
                }
                return
            }
            _state.update {
                it.copy(
                    isBuffering = false,
                    errorMessage = error.localizedMessage ?: "Playback failed (${error.errorCodeName})",
                )
            }
        }
    }

    fun clearError() {
        _state.update { it.copy(errorMessage = null) }
    }

    private fun toMediaItem(song: SongEntity, resolvedPath: String? = null): MediaItem {
        val artUri = song.artPath?.takeIf { it.isNotBlank() }?.let { art ->
            if (art.startsWith("http", ignoreCase = true)) Uri.parse(art) else Uri.fromFile(File(art))
        }
        val metadata = MediaMetadata.Builder()
            .setTitle(song.title)
            .setArtist(song.artist)
            .setAlbumTitle(song.album)
            .setArtworkUri(artUri)
            .build()
        val mediaUri = when {
            resolvedPath != null -> {
                if (resolvedPath.startsWith("http", ignoreCase = true)) Uri.parse(resolvedPath)
                else Uri.fromFile(File(resolvedPath))
            }
            song.isOnline -> Uri.parse("yt://${song.videoId}")
            song.path.startsWith("http", ignoreCase = true) -> Uri.parse(song.path)
            else -> Uri.fromFile(File(song.path))
        }
        return MediaItem.Builder()
            .setMediaId(song.path)
            .setUri(mediaUri)
            .setMediaMetadata(metadata)
            .build()
    }

    fun playQueue(songs: List<SongEntity>, startIndex: Int = 0) {
        if (songs.isEmpty()) return
        val mc = controller ?: return
        val safeIndex = startIndex.coerceIn(0, songs.lastIndex)
        radioJob?.cancel()

        val firstSong = songs[safeIndex]
        if (firstSong.isRemote) {
            scope.launch {
                _state.update { it.copy(isBuffering = true, errorMessage = null) }
                try {
                    val persistedQueue = withContext(Dispatchers.IO) { onlinePlayback.persist(songs) }
                    val target = persistedQueue[safeIndex]
                    val source = withContext(Dispatchers.IO) { onlinePlayback.sourceFor(target) }
                    val mediaItems = persistedQueue.mapIndexed { index, song ->
                        if (index == safeIndex) toMediaItem(song, resolvedPath = source.path) else toMediaItem(song)
                    }
                    _state.update {
                        it.copy(
                            queue = persistedQueue,
                            currentIndex = safeIndex,
                            errorMessage = null,
                        )
                    }
                    mc.setMediaItems(mediaItems, safeIndex, 0L)
                    mc.prepare()
                    mc.play()
                    onTrackChanged(target, safeIndex)
                } catch (t: Throwable) {
                    Log.e("PlaybackController", "Online queue playback failed", t)
                    _state.update {
                        it.copy(
                            isBuffering = false,
                            errorMessage = t.message ?: "Unable to stream track",
                        )
                    }
                }
            }
            return
        }

        val mediaItems = songs.map { toMediaItem(it) }
        playbackQueue.setQueue(songs, safeIndex, shuffle = false)
        _state.update {
            it.copy(
                queue = playbackQueue.queue,
                currentIndex = playbackQueue.currentIndex,
                queueSourceKey = collectionKey(playbackQueue.queue),
                isRestoredSession = false,
                isStreaming = firstSong.isRemote,
                errorMessage = null,
            )
        }
        mc.setMediaItems(mediaItems, safeIndex, 0L)
        mc.prepare()
        if (!audioService.isOnCall()) mc.play()
        onTrackChanged(firstSong, safeIndex)
    }

    fun play() {
        if (audioService.isOnCall()) {
            _state.update {
                it.copy(errorMessage = "Playback blocked: Cannot play music during an active call")
            }
            return
        }
        _state.update { it.copy(isRestoredSession = false) }
        controller?.play()
    }

    fun pause() {
        controller?.pause()
    }

    fun togglePlayPause() {
        val mc = controller ?: return
        if (mc.isPlaying) {
            mc.pause()
        } else {
            play()
        }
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

    fun seekRelative(seconds: Int) {
        val dur = _state.value.durationMs
        val target = (_state.value.positionMs + seconds * 1_000L).let { pos ->
            if (dur > 0L) pos.coerceIn(0L, dur) else pos.coerceAtLeast(0L)
        }
        seekTo(target)
    }

    fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        controller?.volume = clamped * clamped
        scope.launch { settingsRepository.updateVolume(clamped) }
    }

    fun toggleShuffle() {
        val next = playbackQueue.toggleShuffle()
        controller?.shuffleModeEnabled = next
        _state.update {
            it.copy(
                isShuffle = next,
                queue = playbackQueue.queue,
                currentIndex = playbackQueue.currentIndex,
            )
        }
        scope.launch {
            settingsRepository.updateShuffle(next)
            saveQueueState()
        }
    }

    fun cycleRepeatMode() {
        val next = playbackQueue.cycleRepeatMode()
        controller?.repeatMode = toMedia3Repeat(next)
        _state.update { it.copy(repeatMode = next) }
        scope.launch { settingsRepository.updateRepeatMode(next) }
    }

    fun addToQueue(song: SongEntity) {
        playbackQueue.addToQueue(song)
        syncQueueToController()
    }

    fun toggleInQueue(song: SongEntity): Boolean {
        val added = playbackQueue.toggleInQueue(song)
        syncQueueToController()
        return added
    }

    fun addNext(song: SongEntity) {
        playbackQueue.addNext(song)
        syncQueueToController()
    }

    fun moveQueueItem(oldIndex: Int, newIndex: Int, rotationSongPath: String? = null) {
        playbackQueue.moveItem(oldIndex, newIndex, rotationSongPath)
        syncQueueToController()
    }

    fun removeFromQueue(index: Int) {
        playbackQueue.removeFromQueue(index)
        syncQueueToController()
    }

    fun shuffleUpcomingQueue(rotationSongPath: String? = null) {
        playbackQueue.shuffleUpcomingQueue(rotationSongPath)
        syncQueueToController()
    }

    fun clearUpNext() {
        playbackQueue.clearUpNext()
        syncQueueToController()
    }

    fun clearQueue() {
        playbackQueue.clearQueue()
        controller?.stop()
        controller?.clearMediaItems()
        _state.update {
            it.copy(
                queue = emptyList(),
                currentSong = null,
                currentIndex = -1,
                positionMs = 0L,
                durationMs = 0L,
                isPlaying = false,
            )
        }
        scope.launch { saveQueueState() }
    }

    private fun syncQueueToController() {
        val mc = controller
        val q = playbackQueue.queue
        val idx = playbackQueue.currentIndex
        _state.update {
            it.copy(
                queue = q,
                currentIndex = idx,
                currentSong = playbackQueue.currentSong,
            )
        }
        if (mc != null && q.isNotEmpty() && idx in q.indices) {
            val curPos = mc.currentPosition.coerceAtLeast(0L)
            val wasPlaying = mc.isPlaying
            mc.setMediaItems(q.map { toMediaItem(it) }, idx, curPos)
            mc.prepare()
            if (wasPlaying) mc.play()
        }
        scope.launch { saveQueueState() }
    }

    private suspend fun restoreSavedSession(
        mc: MediaController,
        settings: com.looper.music.data.settings.AppSettingsState,
    ) {
        if (!settings.persistQueue) {
            settingsRepository.updateLastQueueState(emptyList(), -1, null, 0L)
            return
        }
        val songMap = withContext(Dispatchers.IO) {
            val ids = (settings.lastQueueSongIds + listOfNotNull(settings.lastPlayedSongId)).distinct()
            ids.mapNotNull { id -> songDao.getById(id)?.let { id to it } }.toMap()
        }
        val restored = playbackQueue.restoreSavedQueue(
            savedSongIds = settings.lastQueueSongIds,
            savedIndex = settings.lastQueueIndex,
            lastPlayedSongId = settings.lastPlayedSongId,
            lastPositionMs = settings.lastPositionMs,
            lookupSong = { songMap[it] },
        ) ?: return

        val song = restored.currentSong ?: return
        val parsedLyrics = song.lyrics?.let(LrcParser::parse).orEmpty()
        _state.update {
            it.copy(
                queue = restored.queue,
                currentIndex = restored.currentIndex,
                currentSong = song,
                positionMs = restored.positionMs,
                durationMs = song.durationMs ?: 0L,
                queueSourceKey = restored.queueSourceKey,
                isRestoredSession = true,
                lyrics = parsedLyrics,
                activeLyricIndex = LrcParser.activeLineIndex(
                    parsedLyrics,
                    restored.positionMs,
                    song.lyricsOffsetMs ?: 0,
                ),
            )
        }
        equalizerEngine.onSongChanged(song)
        mc.setMediaItems(restored.queue.map { toMediaItem(it) }, restored.currentIndex, restored.positionMs)
        mc.prepare()
        pushWidgetState()
        if (settings.resumeOnStart && !audioService.isOnCall()) {
            delay(RESTORE_PLAYBACK_DELAY_MS)
            mc.play()
        }
    }

    private suspend fun saveQueueState() {
        val settings = settingsRepository.settings.first()
        if (!settings.persistQueue) return
        val q = playbackQueue.queue
        val songIds = q.map { it.id }
        settingsRepository.updateLastQueueState(
            songIds = songIds,
            index = playbackQueue.currentIndex,
            lastSongId = playbackQueue.currentSong?.id,
            positionMs = _state.value.positionMs,
        )
    }

    private suspend fun savePerSongProgress(song: SongEntity?, positionMs: Long, durationMs: Long) {
        if (song == null) return
        val settings = settingsRepository.settings.first()
        if (!settings.keepSongProgress) return
        val remaining = durationMs - positionMs
        val isFinished = durationMs > 0L && remaining <= PER_SONG_PROGRESS_END_THRESHOLD_MS
        val valueMs = if (isFinished) 0L else positionMs.coerceAtLeast(0L)
        if (song.lastPositionMs == valueMs) return
        withContext(Dispatchers.IO) {
            songDao.updateLastPosition(song.id, valueMs)
        }
    }

    fun startSleepTimer(minutes: Int = 0, songCount: Int? = null) {
        sleepTimerJob?.cancel()
        if (minutes <= 0 && (songCount == null || songCount <= 0)) {
            _state.update { it.copy(sleepTimerRemainingMs = null, sleepTimerSongsRemaining = null) }
            return
        }
        if (songCount != null && songCount > 0) {
            _state.update { it.copy(sleepTimerRemainingMs = null, sleepTimerSongsRemaining = songCount) }
            return
        }
        sleepTimerJob = scope.launch {
            var remaining = minutes * 60_000L
            while (remaining > 0L && isActive) {
                _state.update { it.copy(sleepTimerRemainingMs = remaining, sleepTimerSongsRemaining = null) }
                delay(1_000L)
                remaining -= 1_000L
            }
            _state.update { it.copy(sleepTimerRemainingMs = null, sleepTimerSongsRemaining = null) }
            pause()
        }
    }

    private fun onTrackChanged(song: SongEntity?, index: Int) {
        if (index in playbackQueue.queue.indices) {
            playbackQueue.setCurrentIndex(index)
        }
        val prevSongsRemaining = _state.value.sleepTimerSongsRemaining
        if (prevSongsRemaining != null) {
            val nextRemaining = prevSongsRemaining - 1
            if (nextRemaining <= 0) {
                _state.update { it.copy(sleepTimerSongsRemaining = null) }
                pause()
            } else {
                _state.update { it.copy(sleepTimerSongsRemaining = nextRemaining) }
            }
        }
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
                activePlayEventId = playEventDao.insertAndPrune(
                    PlayEventEntity(
                        songId = song.id,
                        songPath = song.path,
                        songTitle = song.title,
                        artist = song.artist,
                        album = song.album,
                        genre = song.genre,
                        durationMs = song.durationMs,
                        playedAt = now,
                    ),
                    maxEntries = PLAY_EVENT_MAX_ENTRIES,
                    trimCount = PLAY_EVENT_TRIM_COUNT,
                )
                saveQueueState()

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
        val song = SongEntity(
            path = "yt:${track.videoId}",
            title = track.title,
            artist = track.artist,
            album = track.album,
            durationMs = track.durationSeconds * 1000L,
            artPath = track.thumbnailUrl,
            dateAdded = System.currentTimeMillis(),
        )
        playOnlineSongAndRadio(song, track.videoId)
    }

    fun playOnlineSongs(songs: List<OnlineSong>, startIndex: Int = 0) {
        if (songs.isEmpty()) return
        playQueue(songs.map { it.toSongEntity() }, startIndex)
    }

    private fun playOnlineSongAndRadio(rawSong: SongEntity, videoId: String) {
        val mc = controller ?: return
        radioJob?.cancel()
        scope.launch {
            _state.update { it.copy(isBuffering = true, errorMessage = null) }
            try {
                val persisted = withContext(Dispatchers.IO) { onlinePlayback.persist(rawSong) }
                val source = withContext(Dispatchers.IO) { onlinePlayback.sourceFor(persisted) }
                val updatedSong = persisted.copy(
                    codec = source.codec ?: persisted.codec,
                    bitrateKbps = source.bitrateKbps ?: persisted.bitrateKbps,
                    sampleRateHz = source.sampleRateHz ?: persisted.sampleRateHz,
                )
                val item = toMediaItem(updatedSong, resolvedPath = source.path)
                _state.update {
                    it.copy(
                        queue = listOf(updatedSong),
                        currentIndex = 0,
                        errorMessage = null,
                    )
                }
                mc.setMediaItem(item)
                mc.prepare()
                mc.play()
                onTrackChanged(updatedSong, 0)

                radioJob = launch {
                    val radioSongs = runCatching {
                        withContext(Dispatchers.IO) {
                            val fetched = onlineApi.radio(videoId, automatic = true).take(15)
                            if (fetched.isEmpty()) emptyList()
                            else onlinePlayback.persist(fetched.map { it.toSongEntity() })
                        }
                    }.getOrDefault(emptyList())
                    if (radioSongs.isNotEmpty() && _state.value.currentSong?.videoId == videoId) {
                        val existingPaths = _state.value.queue.mapTo(mutableSetOf()) { it.path }
                        val toAppend = radioSongs.filter { existingPaths.add(it.path) }
                        if (toAppend.isNotEmpty()) {
                            _state.update { it.copy(queue = it.queue + toAppend) }
                            mc.addMediaItems(toAppend.map { toMediaItem(it) })
                        }
                    }
                }
            } catch (t: Throwable) {
                Log.e("PlaybackController", "playOnlineTrack($videoId) failed", t)
                _state.update {
                    it.copy(
                        isBuffering = false,
                        errorMessage = t.message ?: "Unable to stream track",
                    )
                }
            }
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
                        if (now - lastProgressSaveWallMs >= PROGRESS_SAVE_INTERVAL_MS) {
                            lastProgressSaveWallMs = now
                            val currentSong = _state.value.currentSong
                            launch {
                                savePerSongProgress(currentSong, pos, dur)
                                saveQueueState()
                            }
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

    companion object {
        const val PROGRESS_SAVE_INTERVAL_MS = 60_000L
        const val LISTEN_CHECKPOINT_INTERVAL_MS = 20_000L
        const val BUFFERING_DEBOUNCE_MS = 300L
        const val RESTORE_PLAYBACK_DELAY_MS = 500L
        const val PER_SONG_PROGRESS_END_THRESHOLD_MS = 3_000L
        const val BECOMING_NOISY_RESUME_WINDOW_MS = 30L * 60_000L
        const val PLAY_EVENT_MAX_ENTRIES = 20_000
        const val PLAY_EVENT_TRIM_COUNT = 500
    }
}
