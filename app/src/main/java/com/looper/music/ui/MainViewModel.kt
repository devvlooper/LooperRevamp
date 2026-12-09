package com.looper.music.ui

import android.content.Context
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.looper.music.core.defaults.AppDefaults
import com.looper.music.core.defaults.LyricsStyle
import com.looper.music.core.defaults.PlayerStyle
import com.looper.music.core.defaults.SongSortOption
import com.looper.music.core.services.GithubReleaseInfo
import com.looper.music.core.services.GithubUpdateChecker
import com.looper.music.core.theme.AppColors
import com.looper.music.core.theme.ArtworkColorExtractor
import com.looper.music.core.theme.ArtworkThemePalette
import com.looper.music.data.backup.BackupManager
import com.looper.music.data.db.AlbumDao
import com.looper.music.data.db.AlbumEntity
import com.looper.music.data.db.ArtistDao
import com.looper.music.data.db.ArtistEntity
import com.looper.music.data.db.PlayEventDao
import com.looper.music.data.db.PlayEventEntity
import com.looper.music.data.db.PlaylistDao
import com.looper.music.data.db.PlaylistEntity
import com.looper.music.data.db.SongDao
import com.looper.music.data.db.SongEntity
import com.looper.music.data.scanner.LibraryScanner
import com.looper.music.data.scanner.ScanProgress
import com.looper.music.data.settings.AppSettingsState
import com.looper.music.data.settings.SettingsRepository
import com.looper.music.BuildConfig
import com.looper.music.features.analyze.AnalyzeCalculator
import com.looper.music.features.analyze.AnalyzeSnapshot
import com.looper.music.features.online.GuestFeedService
import com.looper.music.features.online.InnerTubeClient
import com.looper.music.features.online.OnlineApi
import com.looper.music.features.online.OnlineShelf
import com.looper.music.features.online.OnlineSong
import com.looper.music.features.online.OnlineTrack
import com.looper.music.platform.AudioOutputInfo
import com.looper.music.platform.AudioSystemInfo
import com.looper.music.platform.LauncherIcons
import com.looper.music.platform.TouchHaptics
import com.looper.music.playback.PlaybackController
import com.looper.music.playback.PlaybackUiState
import com.looper.music.playback.dsp.AutoEqIndexEntry
import com.looper.music.playback.dsp.AutoEqRepository
import com.looper.music.playback.dsp.DspConfig
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class MainViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val songDao: SongDao,
    private val albumDao: AlbumDao,
    private val artistDao: ArtistDao,
    private val playlistDao: PlaylistDao,
    private val playEventDao: PlayEventDao,
    private val scanner: LibraryScanner,
    private val settingsRepository: SettingsRepository,
    private val autoEqRepository: AutoEqRepository,
    private val backupManager: BackupManager,
    private val innerTubeClient: InnerTubeClient,
    private val onlineApi: OnlineApi,
    private val guestFeedService: GuestFeedService,
    private val githubUpdateChecker: GithubUpdateChecker,
    val playback: PlaybackController,
) : ViewModel() {

    val settings: StateFlow<AppSettingsState> = settingsRepository.settings.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        AppSettingsState(),
    )

    val playbackState: StateFlow<PlaybackUiState> = playback.state
    val scanProgress: StateFlow<ScanProgress> = scanner.progress

    val songs: StateFlow<List<SongEntity>> = combine(
        songDao.observeAllSongs(),
        settings,
    ) { list, cfg ->
        val sorted = when (cfg.songSortOption) {
            SongSortOption.TitleAZ -> list.sortedBy { it.title.lowercase() }
            SongSortOption.ArtistAZ -> list.sortedBy { (it.artist ?: "").lowercase() }
            SongSortOption.AlbumAZ -> list.sortedBy { (it.album ?: "").lowercase() }
            SongSortOption.DateAddedNewest -> list.sortedByDescending { it.dateAdded }
            SongSortOption.DurationLongest -> list.sortedByDescending { it.durationMs ?: 0L }
            SongSortOption.MostPlayed -> list.sortedByDescending { it.playCount }
        }
        if (cfg.sortAscending) sorted else sorted.reversed()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val favoriteSongs: StateFlow<List<SongEntity>> = songDao.observeFavorites()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val recentSongs: StateFlow<List<SongEntity>> = songDao.observeRecentlyPlayed()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val albums: StateFlow<List<AlbumEntity>> = albumDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val artists: StateFlow<List<ArtistEntity>> = artistDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val playlists: StateFlow<List<PlaylistEntity>> = playlistDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val playEvents: StateFlow<List<PlayEventEntity>> = playEventDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val analyzeSnapshot: StateFlow<AnalyzeSnapshot> = combine(songs, playEvents) { s, e ->
        AnalyzeCalculator.compute(s, e)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AnalyzeSnapshot())

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    val searchResults: StateFlow<List<SongEntity>> = combine(_searchQuery, songs) { query, all ->
        val q = query.trim()
        if (q.isEmpty()) emptyList()
        else all.filter { s ->
            s.title.contains(q, ignoreCase = true) ||
                (s.artist?.contains(q, ignoreCase = true) == true) ||
                (s.album?.contains(q, ignoreCase = true) == true) ||
                (s.lyrics?.contains(q, ignoreCase = true) == true)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _onlineSearchResults = MutableStateFlow<List<OnlineTrack>>(emptyList())
    val onlineSearchResults: StateFlow<List<OnlineTrack>> = _onlineSearchResults.asStateFlow()

    private val _onlineShelves = MutableStateFlow<List<OnlineShelf>>(emptyList())
    val onlineShelves: StateFlow<List<OnlineShelf>> = _onlineShelves.asStateFlow()

    private val _isOnlineLoading = MutableStateFlow(false)
    val isOnlineLoading: StateFlow<Boolean> = _isOnlineLoading.asStateFlow()

    private val _onlineError = MutableStateFlow<String?>(null)
    val onlineError: StateFlow<String?> = _onlineError.asStateFlow()

    private var onlineSearchJob: Job? = null
    private var onlineFeedJob: Job? = null

    private val _dspConfig = MutableStateFlow(DspConfig())
    val dspConfig: StateFlow<DspConfig> = _dspConfig.asStateFlow()

    private val _autoEqResults = MutableStateFlow<List<AutoEqIndexEntry>>(emptyList())
    val autoEqResults: StateFlow<List<AutoEqIndexEntry>> = _autoEqResults.asStateFlow()

    private val _selectedAutoEqName = MutableStateFlow<String?>(null)
    val selectedAutoEqName: StateFlow<String?> = _selectedAutoEqName.asStateFlow()

    private val _artworkPalette = MutableStateFlow(ArtworkThemePalette(AppColors.Lime, AppColors.Sand))
    val artworkPalette: StateFlow<ArtworkThemePalette> = _artworkPalette.asStateFlow()

    private val _audioSystemInfo = MutableStateFlow<AudioSystemInfo?>(null)
    val audioSystemInfo: StateFlow<AudioSystemInfo?> = _audioSystemInfo.asStateFlow()

    private val _latestRelease = MutableStateFlow<GithubReleaseInfo?>(null)
    val latestRelease: StateFlow<GithubReleaseInfo?> = _latestRelease.asStateFlow()

    init {
        viewModelScope.launch {
            playback.state
                .map { it.currentSong?.artPath }
                .distinctUntilChanged()
                .collect { artPath ->
                    val extracted = ArtworkColorExtractor.extract(artPath)
                    if (extracted != null) {
                        _artworkPalette.value = extracted
                        val cfg = settings.value
                        if ((cfg.enableDynamicTheming || cfg.dynamicAccentColor) && cfg.saveDynamicColor) {
                            settingsRepository.updateAccentColor(extracted.primary.toArgb())
                        }
                    }
                }
        }
        viewModelScope.launch(Dispatchers.IO) {
            _audioSystemInfo.value = AudioOutputInfo.collect(context)
        }
        viewModelScope.launch {
            settings
                .map { BuildConfig.ENABLE_ONLINE_STREAMING && it.enableInternet && it.onlineEnabled }
                .distinctUntilChanged()
                .collect { onlineActive ->
                    if (onlineActive) {
                        refreshOnlineFeed(force = false)
                    } else {
                        _onlineShelves.value = emptyList()
                        _onlineSearchResults.value = emptyList()
                    }
                }
        }
    }

    fun refreshLibrary() {
        viewModelScope.launch { scanner.scanDeviceLibrary() }
    }

    fun refreshOnlineFeed(force: Boolean = true) {
        if (!BuildConfig.ENABLE_ONLINE_STREAMING) return
        val cfg = settings.value
        if (!cfg.enableInternet || !cfg.onlineEnabled) return
        onlineFeedJob?.cancel()
        onlineFeedJob = viewModelScope.launch {
            _isOnlineLoading.value = true
            _onlineError.value = null
            runCatching {
                val shelves = guestFeedService.buildGuestFeed(force = force)
                if (shelves.isNotEmpty()) shelves
                else onlineApi.home(pages = 2, automatic = !force).first
            }.onSuccess { shelves ->
                _onlineShelves.value = shelves
            }.onFailure { t ->
                _onlineError.value = t.message ?: "Failed to load online feed"
            }
            _isOnlineLoading.value = false
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
        onlineSearchJob?.cancel()
        val trimmed = query.trim()
        val cfg = settings.value
        if (trimmed.isEmpty()) {
            _onlineSearchResults.value = emptyList()
            return
        }
        if (BuildConfig.ENABLE_ONLINE_STREAMING && cfg.enableInternet && cfg.onlineEnabled && trimmed.length >= 2) {
            onlineSearchJob = viewModelScope.launch {
                delay(250L)
                runCatching {
                    onlineApi.searchSongs(trimmed).first
                        .distinctBy { it.videoId }
                        .map { it.toOnlineTrack() }
                }.onSuccess { results ->
                    _onlineSearchResults.value = results
                }.onFailure { t ->
                    _onlineError.value = t.message ?: "Online search failed"
                }
            }
        }
    }

    fun playSong(song: SongEntity, queue: List<SongEntity> = songs.value) {
        hapticTap()
        val list = if (queue.isEmpty()) listOf(song) else queue
        val idx = list.indexOfFirst { it.id == song.id }.coerceAtLeast(0)
        playback.playQueue(list, idx)
    }

    fun playOnlineTrack(track: OnlineTrack) {
        hapticTap()
        playback.playOnlineTrack(track)
    }

    fun playOnlineSong(song: OnlineSong, queue: List<OnlineSong> = emptyList()) {
        hapticTap()
        if (queue.isNotEmpty()) {
            val idx = queue.indexOfFirst { it.videoId == song.videoId }.coerceAtLeast(0)
            playback.playOnlineSongs(queue, idx)
        } else {
            playback.playOnlineTrack(song.toOnlineTrack())
        }
    }

    fun clearPlaybackError() = playback.clearError()
    fun clearOnlineError() { _onlineError.value = null }

    fun toggleFavorite(song: SongEntity) {
        hapticTap()
        viewModelScope.launch(Dispatchers.IO) {
            songDao.setFavorite(song.id, !song.isFavorite)
        }
    }

    fun createPlaylist(name: String, initialSongs: List<SongEntity> = emptyList()) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        val now = System.currentTimeMillis()
        viewModelScope.launch(Dispatchers.IO) {
            playlistDao.upsert(
                PlaylistEntity(
                    name = trimmed,
                    songPaths = initialSongs.map { it.path },
                    dateCreated = now,
                    dateModified = now,
                )
            )
        }
    }

    fun deletePlaylist(id: Long) {
        viewModelScope.launch(Dispatchers.IO) { playlistDao.deleteById(id) }
    }

    // Equalizer & AutoEQ controls
    fun setEqualizerEnabled(enabled: Boolean) {
        _dspConfig.value = _dspConfig.value.copy(enabled = enabled)
        playback.applyDspConfig(_dspConfig.value)
    }

    fun updateEqSlot(slot: Int, value: Double) {
        val updated = _dspConfig.value.gains.toMutableList()
        while (updated.size < 48) updated.add(0.0)
        updated[slot] = value
        _dspConfig.value = _dspConfig.value.copy(gains = updated)
        playback.applyDspConfig(_dspConfig.value)
    }

    fun resetEqFlat() {
        _dspConfig.value = _dspConfig.value.copy(
            gains = AppDefaults.createDefaultEqualizerGains(),
            autoEqBandsDb = null,
            autoEqPreampDb = 0.0,
        )
        _selectedAutoEqName.value = null
        playback.applyDspConfig(_dspConfig.value)
    }

    fun searchAutoEq(query: String) {
        viewModelScope.launch {
            autoEqRepository.loadIndex()
            _autoEqResults.value = autoEqRepository.search(query)
        }
    }

    fun applyAutoEq(entry: AutoEqIndexEntry) {
        viewModelScope.launch {
            val profile = autoEqRepository.fetchProfile(entry) ?: return@launch
            val (preamp, bands) = autoEqRepository.evaluateAt18Bands(profile)
            _selectedAutoEqName.value = profile.name
            _dspConfig.value = _dspConfig.value.copy(
                enabled = true,
                autoEqBandsDb = bands,
                autoEqPreampDb = preamp,
            )
            playback.applyDspConfig(_dspConfig.value)
        }
    }

    suspend fun exportBackupJson(password: String? = null): String = backupManager.exportJson(password)

    suspend fun importBackupJson(raw: String, password: String? = null): Int = backupManager.importJson(raw, password)

    fun checkForUpdates() {
        viewModelScope.launch {
            _latestRelease.value = githubUpdateChecker.checkLatestRelease()
        }
    }

    fun setDarkTheme(enabled: Boolean) = viewModelScope.launch { settingsRepository.updateDarkTheme(enabled) }
    fun setDynamicTheming(enabled: Boolean) = viewModelScope.launch { settingsRepository.updateDynamicTheming(enabled) }
    fun setFontFamily(family: String) = viewModelScope.launch { settingsRepository.updateFontFamily(family) }
    fun setPlayerStyle(style: PlayerStyle) = viewModelScope.launch { settingsRepository.updatePlayerStyle(style) }
    fun setLyricsStyle(style: LyricsStyle) = viewModelScope.launch { settingsRepository.updateLyricsStyle(style) }
    fun setStopOnTaskRemoved(enabled: Boolean) = viewModelScope.launch { settingsRepository.updateStopOnTaskRemoved(enabled) }
    fun setEnableInternet(enabled: Boolean) = viewModelScope.launch { settingsRepository.updateEnableInternet(enabled) }
    fun setOnlineEnabled(enabled: Boolean) = viewModelScope.launch { settingsRepository.updateOnlineEnabled(enabled) }
    fun setSongSort(option: SongSortOption, ascending: Boolean) = viewModelScope.launch {
        settingsRepository.updateSongSort(option, ascending)
    }

    fun setLauncherIcon(iconId: String): Result<Unit> = LauncherIcons(context).setIcon(iconId)
    fun currentLauncherIcon(): String = LauncherIcons(context).getCurrentIconId()

    fun setHomeSectionOrder(order: List<String>) = viewModelScope.launch {
        settingsRepository.updateHomeSectionOrder(order)
    }

    fun completeWelcome() = viewModelScope.launch {
        settingsRepository.updateWelcomeCompleted(true)
    }

    fun hapticTap() {
        val cfg = settings.value
        if (!cfg.disableHaptics) {
            TouchHaptics.lightTap(context, strength = cfg.hapticStrength)
        }
    }
}
