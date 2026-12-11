package com.looper.music.ui

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.looper.music.R
import com.looper.music.core.defaults.AppDefaults
import com.looper.music.core.defaults.LibrarySortOption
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
import com.looper.music.data.scanner.FULL_PLAYS_COMPARATOR
import com.looper.music.data.scanner.LibraryScanner
import com.looper.music.data.scanner.MediaStoreWriteService
import com.looper.music.data.scanner.ScanProgress
import com.looper.music.data.scanner.compareByFullPlays
import com.looper.music.data.settings.AppSettingsState
import com.looper.music.data.settings.SettingsRepository
import com.looper.music.BuildConfig
import com.looper.music.features.analyze.AnalyzeCalculator
import com.looper.music.features.analyze.AnalyzeSnapshot
import com.looper.music.features.online.GuestFeedService
import com.looper.music.features.online.InnerTubeClient
import com.looper.music.features.online.OnlineApi
import com.looper.music.features.online.OnlineCache
import com.looper.music.features.online.OnlineCollection
import com.looper.music.features.online.OnlineMood
import com.looper.music.features.online.OnlineParsers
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
import com.looper.music.ui.screens.search.RecentSearches
import com.looper.music.ui.sheets.SongEditResult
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
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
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
    private val mediaStoreWriteService: MediaStoreWriteService,
    private val onlineCache: OnlineCache,
    private val settingsRepository: SettingsRepository,
    private val autoEqRepository: AutoEqRepository,
    private val backupManager: BackupManager,
    private val innerTubeClient: InnerTubeClient,
    private val onlineApi: OnlineApi,
    private val guestFeedService: GuestFeedService,
    private val githubUpdateChecker: GithubUpdateChecker,
    private val recentSearchesStore: RecentSearches,
    val playback: PlaybackController,
) : ViewModel() {

    val settings: StateFlow<AppSettingsState> = settingsRepository.settings.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        AppSettingsState(),
    )

    val playbackState: StateFlow<PlaybackUiState> = playback.state
    val scanProgress: StateFlow<ScanProgress> = scanner.progress
    val recentSearches: StateFlow<List<String>> = recentSearchesStore.searches

    init {
        viewModelScope.launch { recentSearchesStore.load() }
    }

    fun addRecentSearch(query: String) {
        viewModelScope.launch { recentSearchesStore.add(query) }
    }

    fun removeRecentSearch(query: String) {
        viewModelScope.launch { recentSearchesStore.remove(query) }
    }

    fun clearRecentSearches() {
        viewModelScope.launch { recentSearchesStore.clear() }
    }

    private val _isLibraryInitialized = MutableStateFlow(false)
    val isLibraryInitialized: StateFlow<Boolean> = _isLibraryInitialized.asStateFlow()

    val pendingEnrichmentCount: StateFlow<Int> = songDao.observePendingEnrichmentCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    private val _cachedOnlineIds = MutableStateFlow<Set<String>>(emptySet())
    val cachedOnlineIds: StateFlow<Set<String>> = _cachedOnlineIds.asStateFlow()

    private var lastScanAtMs: Long = 0L

    val songs: StateFlow<List<SongEntity>> = combine(
        songDao.observeAllSongs().onEach { _isLibraryInitialized.value = true },
        settings,
    ) { list, cfg ->
        val asc = cfg.sortAscending
        when (cfg.songSortStrategy) {
            LibrarySortOption.Title -> if (asc) {
                list.sortedBy { it.title.lowercase() }
            } else {
                list.sortedByDescending { it.title.lowercase() }
            }
            LibrarySortOption.Artist -> {
                val base = compareBy<SongEntity> { (it.artist ?: "").lowercase() }
                val cmp = if (asc) base.thenBy { it.title.lowercase() }
                else base.reversed().thenBy { it.title.lowercase() }
                list.sortedWith(cmp)
            }
            LibrarySortOption.Album -> {
                val base = compareBy<SongEntity> { (it.album ?: "").lowercase() }
                val cmp = if (asc) base.thenBy { it.trackNumber ?: Int.MAX_VALUE }
                else base.reversed().thenBy { it.trackNumber ?: Int.MAX_VALUE }
                list.sortedWith(cmp)
            }
            LibrarySortOption.DateAdded -> if (asc) {
                list.sortedBy { it.dateAdded }
            } else {
                list.sortedByDescending { it.dateAdded }
            }
            LibrarySortOption.Duration -> if (asc) {
                list.sortedBy { it.durationMs ?: 0L }
            } else {
                list.sortedByDescending { it.durationMs ?: 0L }
            }
            LibrarySortOption.Year -> if (asc) {
                list.sortedBy { it.year ?: 0 }
            } else {
                list.sortedByDescending { it.year ?: 0 }
            }
            LibrarySortOption.PlayCount -> if (asc) {
                list.sortedBy { it.playCount }
            } else {
                list.sortedByDescending { it.playCount }
            }
            LibrarySortOption.LastPlayed -> if (asc) {
                list.sortedBy { it.lastPlayed ?: 0L }
            } else {
                list.sortedByDescending { it.lastPlayed ?: 0L }
            }
            LibrarySortOption.FullPlays -> if (asc) {
                list.sortedWith { a, b -> compareByFullPlays(b, a) }
            } else {
                list.sortedWith(FULL_PLAYS_COMPARATOR)
            }
        }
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

    private val _onlineMoods = MutableStateFlow<List<OnlineMood>>(emptyList())
    val onlineMoods: StateFlow<List<OnlineMood>> = _onlineMoods.asStateFlow()

    private val _activeOnlineMood = MutableStateFlow<OnlineMood?>(null)
    val activeOnlineMood: StateFlow<OnlineMood?> = _activeOnlineMood.asStateFlow()

    private val _onlineContinuation = MutableStateFlow<String?>(null)
    val onlineContinuation: StateFlow<String?> = _onlineContinuation.asStateFlow()

    private val _isLoadingMoreOnline = MutableStateFlow(false)
    val isLoadingMoreOnline: StateFlow<Boolean> = _isLoadingMoreOnline.asStateFlow()

    private val _onlineMoreFailed = MutableStateFlow(false)
    val onlineMoreFailed: StateFlow<Boolean> = _onlineMoreFailed.asStateFlow()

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
            _cachedOnlineIds.value = onlineCache.cachedIds()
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
                        _onlineMoods.value = emptyList()
                        _activeOnlineMood.value = null
                        _onlineContinuation.value = null
                        _onlineMoreFailed.value = false
                        _onlineSearchResults.value = emptyList()
                    }
                }
        }
    }

    fun refreshLibrary() {
        lastScanAtMs = System.currentTimeMillis()
        viewModelScope.launch { scanner.scanDeviceLibrary() }
    }

    fun refreshIfStale(staleAfterMs: Long = 10 * 60_000L) {
        val now = System.currentTimeMillis()
        if (scanProgress.value.isScanning) return
        if (now - lastScanAtMs < staleAfterMs) return
        refreshLibrary()
    }

    fun refreshOnlineFeed(force: Boolean = true, mood: OnlineMood? = _activeOnlineMood.value) {
        if (!BuildConfig.ENABLE_ONLINE_STREAMING) return
        val cfg = settings.value
        if (!cfg.enableInternet || !cfg.onlineEnabled) return
        onlineFeedJob?.cancel()
        onlineFeedJob = viewModelScope.launch {
            _isOnlineLoading.value = true
            _onlineError.value = null
            _onlineMoreFailed.value = false
            runCatching {
                val guestShelves = if (mood == null) {
                    guestFeedService.buildGuestFeed(force = force)
                } else {
                    emptyList()
                }
                if (guestShelves.isNotEmpty()) {
                    Triple(guestShelves, _onlineMoods.value, null)
                } else {
                    onlineApi.home(params = mood?.params, pages = 2, automatic = !force)
                }
            }.onSuccess { (shelves, moods, token) ->
                _onlineShelves.value = shelves
                if (moods.isNotEmpty() || mood == null) {
                    _onlineMoods.value = moods
                }
                _onlineContinuation.value = token
            }.onFailure { t ->
                _onlineError.value = t.message ?: "Failed to load online feed"
            }
            _isOnlineLoading.value = false
        }
    }

    suspend fun refreshOnlineFeedAndWait(force: Boolean = true): Boolean {
        refreshOnlineFeed(force = force)
        onlineFeedJob?.join()
        return _onlineError.value == null
    }

    fun selectOnlineMood(mood: OnlineMood) {
        val next = if (_activeOnlineMood.value == mood) null else mood
        _activeOnlineMood.value = next
        refreshOnlineFeed(force = true, mood = next)
    }

    fun loadMoreOnline() {
        val token = _onlineContinuation.value ?: return
        if (_isLoadingMoreOnline.value || !BuildConfig.ENABLE_ONLINE_STREAMING) return
        val cfg = settings.value
        if (!cfg.enableInternet || !cfg.onlineEnabled) return
        viewModelScope.launch {
            _isLoadingMoreOnline.value = true
            _onlineMoreFailed.value = false
            runCatching {
                onlineApi.homeMore(continuation = token, automatic = true)
            }.onSuccess { (moreShelves, nextToken) ->
                if (moreShelves.isNotEmpty()) {
                    _onlineShelves.value = _onlineShelves.value + moreShelves
                }
                _onlineContinuation.value = nextToken
            }.onFailure {
                _onlineMoreFailed.value = true
            }
            _isLoadingMoreOnline.value = false
        }
    }

    fun playOnlineCollectionOrRadio(collection: OnlineCollection) {
        hapticTap()
        viewModelScope.launch {
            runCatching {
                if (collection.isRadio) {
                    onlineApi.radioPlaylist(collection.browseId)
                } else {
                    val pageId = if (
                        collection.mixKind == com.looper.music.features.online.MixKind.EDITORIAL_PLAYLIST &&
                        !collection.browseId.startsWith("VL")
                    ) {
                        "VL${collection.browseId}"
                    } else {
                        collection.browseId
                    }
                    onlineApi.page(pageId).songs
                }
            }.onSuccess { songs ->
                if (songs.isNotEmpty()) {
                    playback.playOnlineSongs(songs, 0)
                }
            }.onFailure { t ->
                _onlineError.value = t.message ?: "Failed to play online collection"
            }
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
    fun updateSettings(block: suspend SettingsRepository.() -> Unit) = viewModelScope.launch {
        settingsRepository.block()
    }
    fun setSongSort(option: SongSortOption, ascending: Boolean) = viewModelScope.launch {
        settingsRepository.updateSongSort(option, ascending)
    }

    fun setSongSortStrategy(strategy: LibrarySortOption) = viewModelScope.launch {
        val cfg = settings.value
        if (cfg.songSortStrategy == strategy) {
            settingsRepository.updateSortAscending(!cfg.sortAscending)
        } else {
            settingsRepository.updateSongSortStrategy(strategy, cfg.sortAscending)
        }
    }

    fun toggleSortOrder() = viewModelScope.launch {
        settingsRepository.updateSortAscending(!settings.value.sortAscending)
    }

    fun setSongsFavorite(targetSongs: List<SongEntity>, favorite: Boolean) {
        if (targetSongs.isEmpty()) return
        hapticTap()
        viewModelScope.launch(Dispatchers.IO) {
            targetSongs.forEach { songDao.setFavorite(it.id, favorite) }
        }
    }

    fun addSongsToPlaylist(playlist: PlaylistEntity, songsToAdd: List<SongEntity>) {
        if (songsToAdd.isEmpty()) return
        val now = System.currentTimeMillis()
        viewModelScope.launch(Dispatchers.IO) {
            val existing = playlistDao.getById(playlist.id) ?: playlist
            val merged = (existing.songPaths + songsToAdd.map { it.path }).distinct()
            playlistDao.update(existing.copy(songPaths = merged, dateModified = now))
        }
    }

    fun removeSongFromPlaylist(playlist: PlaylistEntity, song: SongEntity) {
        val now = System.currentTimeMillis()
        viewModelScope.launch(Dispatchers.IO) {
            val existing = playlistDao.getById(playlist.id) ?: playlist
            val updated = existing.songPaths.filterNot { it == song.path }
            playlistDao.update(existing.copy(songPaths = updated, dateModified = now))
        }
    }

    fun reorderPlaylistSong(playlist: PlaylistEntity, fromIndex: Int, toIndex: Int) {
        if (fromIndex == toIndex) return
        val now = System.currentTimeMillis()
        viewModelScope.launch(Dispatchers.IO) {
            val existing = playlistDao.getById(playlist.id) ?: playlist
            if (fromIndex !in existing.songPaths.indices || toIndex !in existing.songPaths.indices) return@launch
            val updated = existing.songPaths.toMutableList()
            val item = updated.removeAt(fromIndex)
            updated.add(toIndex, item)
            playlistDao.update(existing.copy(songPaths = updated, dateModified = now))
        }
    }

    fun renamePlaylist(playlist: PlaylistEntity, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return
        val now = System.currentTimeMillis()
        viewModelScope.launch(Dispatchers.IO) {
            val existing = playlistDao.getById(playlist.id) ?: playlist
            playlistDao.update(existing.copy(name = trimmed, dateModified = now))
        }
    }

    fun setPlaylistCover(playlist: PlaylistEntity, coverPath: String?) {
        val now = System.currentTimeMillis()
        viewModelScope.launch(Dispatchers.IO) {
            playlistDao.updateCoverPath(playlist.id, coverPath, now)
        }
    }

    fun toggleLibraryPin(key: String) {
        viewModelScope.launch(Dispatchers.IO) {
            settingsRepository.toggleLibraryPin(key)
        }
    }

    fun updateLibraryPins(pins: List<String>) {
        viewModelScope.launch(Dispatchers.IO) {
            settingsRepository.updateLibraryPins(pins)
        }
    }

    suspend fun deleteSongs(songsToDelete: List<SongEntity>): List<String> {
        if (songsToDelete.isEmpty()) return emptyList()
        return mediaStoreWriteService.deleteMediaFilesBatch(songsToDelete.map { it.path })
    }

    fun updateSongMetadata(song: SongEntity, result: SongEditResult) {
        viewModelScope.launch(Dispatchers.IO) {
            val yearInt = result.year.trim().toIntOrNull()
            val artPath = if (result.removeArtwork) null else result.newArtworkUri
            val wroteFile = mediaStoreWriteService.writeMediaTags(
                song = song,
                title = result.title.trim().takeIf { it.isNotEmpty() },
                artist = result.artist.trim(),
                album = result.album.trim(),
                genre = result.genre.trim(),
                year = yearInt,
                lyrics = if (result.lyricsEdited) result.lyrics else null,
                newArtworkPath = artPath,
            )
            if (!wroteFile) {
                songDao.updateMetadata(
                    songId = song.id,
                    title = result.title.trim().ifEmpty { song.title },
                    artist = result.artist.trim().ifEmpty { null },
                    album = result.album.trim().ifEmpty { null },
                    genre = result.genre.trim().ifEmpty { null },
                    year = yearInt,
                    lyrics = if (result.lyricsEdited) result.lyrics.ifBlank { null } else song.lyrics,
                    artPath = if (result.removeArtwork) null else (result.newArtworkUri ?: song.artPath),
                )
            }
        }
    }

    fun playOnlySong(song: SongEntity) {
        hapticTap()
        playback.playQueue(listOf(song), 0)
    }

    fun shareSongs(uiContext: Context, songsToShare: List<SongEntity>) {
        if (songsToShare.isEmpty()) return
        if (songsToShare.all { it.isOnline }) {
            val text = songsToShare.joinToString("\n") { s ->
                "${s.title} - https://music.youtube.com/watch?v=${s.videoId.orEmpty()}"
            }
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
            }
            uiContext.startActivity(Intent.createChooser(sendIntent, uiContext.getString(R.string.share)))
            return
        }

        val localSongs = songsToShare.filter { !it.isOnline }
        val uris = ArrayList<Uri>(localSongs.size)
        for (song in localSongs) {
            val uri = resolveShareUri(uiContext, song.path)
            if (uri != null) uris.add(uri)
        }
        if (uris.isEmpty()) return

        val shareText = if (localSongs.size == 1) {
            uiContext.getString(R.string.shareSongText, localSongs.first().title)
        } else {
            uiContext.getString(R.string.shareSongsText, localSongs.size.toString())
        }

        val intent = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).apply {
                type = "audio/*"
                putExtra(Intent.EXTRA_STREAM, uris.first())
                putExtra(Intent.EXTRA_TEXT, shareText)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = "audio/*"
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                putExtra(Intent.EXTRA_TEXT, shareText)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
        uiContext.startActivity(Intent.createChooser(intent, uiContext.getString(R.string.share)))
    }

    private fun resolveShareUri(uiContext: Context, path: String): Uri? {
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }
        val mediaUri = runCatching {
            uiContext.contentResolver.query(
                collection,
                arrayOf(MediaStore.Audio.Media._ID),
                "${MediaStore.Audio.Media.DATA} = ?",
                arrayOf(path),
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val id = cursor.getLong(cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID))
                    ContentUris.withAppendedId(collection, id)
                } else {
                    null
                }
            }
        }.getOrNull()
        if (mediaUri != null) return mediaUri
        val file = File(path)
        if (!file.exists()) return null
        return runCatching {
            FileProvider.getUriForFile(uiContext, "${uiContext.packageName}.fileprovider", file)
        }.getOrNull()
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
