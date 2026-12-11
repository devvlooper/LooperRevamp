package com.looper.music.ui.screens.library

import androidx.compose.runtime.Immutable
import com.looper.music.core.defaults.SongSortStrategy
import com.looper.music.core.preferences.AppJsonStore
import com.looper.music.data.db.SongDao
import com.looper.music.data.db.SongEntity
import com.looper.music.data.scanner.compareByFullPlays
import com.looper.music.data.settings.SettingsRepository
import com.looper.music.features.online.AccountDataSync
import com.looper.music.features.online.OnlineDownloader
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.ceil
import kotlin.math.max

/**
 * 1:1 port of `PagedQueryKind` (`paged_songs_notifier.dart:L14`).
 */
enum class PagedQueryKind {
    Favorites,
    History,
    Downloads,
}

/**
 * 1:1 port of `SongSource` (`paged_songs_notifier.dart:L17`).
 */
enum class SongSource {
    All,
    OnDevice,
    Youtube,
}

/**
 * 1:1 port of `PagedSongs` (`paged_songs_notifier.dart:L19`).
 */
@Immutable
data class PagedSongs(
    val items: List<SongEntity> = emptyList(),
    val total: Int = 0,
    val loadingMore: Boolean = false,
    val totalMs: Long = 0L,
    val page: Int = 0,
    val source: SongSource = SongSource.All,
) {
    val pageCount: Int
        get() = if (total <= 0) 0 else ceil(total / PagedSongsNotifier.PAGE_SIZE.toDouble()).toInt()
}

/**
 * 1:1 port of `PagedSongsNotifier` (`paged_songs_notifier.dart:L60`).
 */
class PagedSongsNotifier @AssistedInject constructor(
    @Assisted private val kind: PagedQueryKind,
    private val songDao: SongDao,
    private val accountDataSync: AccountDataSync,
    private val settingsRepository: SettingsRepository,
    private val jsonStore: AppJsonStore,
) {
    @AssistedFactory
    interface Factory {
        fun create(kind: PagedQueryKind): PagedSongsNotifier
    }

    companion object {
        const val PAGE_SIZE = 100
        private const val DEBOUNCE_MS = 500L // paged_songs_notifier.dart:L282
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(PagedSongs())
    val state: StateFlow<PagedSongs> = _state.asStateFlow()

    private var downloadDirs: List<String> = emptyList()
    private var source: SongSource = SongSource.All
    private var page: Int = 0
    private var sortStrategy: SongSortStrategy = SongSortStrategy.DateAdded
    private var isAscending: Boolean = false
    private var isOnlineConnected: Boolean = false
    private var debounceJob: Job? = null
    private var disposed = false

    private val isPaged: Boolean get() = kind != PagedQueryKind.Downloads
    private val usesLibrarySort: Boolean
        get() = kind == PagedQueryKind.Favorites || kind == PagedQueryKind.Downloads

    fun start(
        sortStrategy: SongSortStrategy = SongSortStrategy.DateAdded,
        isAscending: Boolean = false,
        onlineConnected: Boolean = false,
    ) {
        this.sortStrategy = sortStrategy
        this.isAscending = isAscending
        this.isOnlineConnected = onlineConnected
        scope.launch {
            _state.value = load(limit = PAGE_SIZE)
        }
        scope.launch {
            songDao.observeAllSongs().collect {
                debounceJob?.cancel()
                debounceJob = scope.launch {
                    delay(DEBOUNCE_MS)
                    if (!disposed) refresh()
                }
            }
        }
    }

    fun updateSort(strategy: SongSortStrategy, ascending: Boolean) {
        if (this.sortStrategy == strategy && this.isAscending == ascending) return
        this.sortStrategy = strategy
        this.isAscending = ascending
        if (usesLibrarySort) {
            scope.launch { refresh() }
        }
    }

    fun updateOnlineConnected(connected: Boolean) {
        if (this.isOnlineConnected == connected) return
        this.isOnlineConnected = connected
        scope.launch { refresh() }
    }

    private suspend fun filteredLocalSongs(search: String? = null): List<SongEntity> {
        val all = songDao.getAllSongs()
        val base = when (kind) {
            PagedQueryKind.Favorites -> all.filter { it.isFavorite }
            PagedQueryKind.History -> all.filter { it.lastPlayed != null }
            PagedQueryKind.Downloads -> {
                if (downloadDirs.isEmpty()) emptyList()
                else all.filter { song ->
                    downloadDirs.any { dir ->
                        val prefix = if (dir.endsWith("/")) dir else "$dir/"
                        song.path.startsWith(prefix)
                    }
                }
            }
        }
        val bySource = when (source) {
            SongSource.All -> base
            SongSource.OnDevice -> base.filter { !it.isRemote }
            SongSource.Youtube -> base.filter { it.isOnline }
        }
        val term = search?.trim().orEmpty()
        return if (term.isEmpty()) {
            bySource
        } else {
            val lower = term.lowercase()
            bySource.filter {
                it.title.lowercase().contains(lower) ||
                    (it.artist?.lowercase()?.contains(lower) == true)
            }
        }
    }

    private fun sortSongs(list: List<SongEntity>): List<SongEntity> {
        if (!usesLibrarySort) {
            return list.sortedByDescending { it.lastPlayed ?: 0L }
        }
        val asc = isAscending
        val comparator = Comparator<SongEntity> { a, b ->
            if (sortStrategy == SongSortStrategy.FullPlays) {
                val cmp = compareByFullPlays(a, b)
                return@Comparator if (asc) -cmp else cmp
            }
            val raw = when (sortStrategy) {
                SongSortStrategy.Title -> a.title.lowercase().compareTo(b.title.lowercase())
                SongSortStrategy.Artist -> {
                    val c = (a.artist ?: "").lowercase().compareTo((b.artist ?: "").lowercase())
                    if (c != 0) c else a.title.lowercase().compareTo(b.title.lowercase())
                }
                SongSortStrategy.Album -> {
                    val c = (a.album ?: "").lowercase().compareTo((b.album ?: "").lowercase())
                    if (c != 0) c else (a.trackNumber ?: 0).compareTo(b.trackNumber ?: 0)
                }
                SongSortStrategy.Duration -> (a.durationMs ?: 0L).compareTo(b.durationMs ?: 0L)
                SongSortStrategy.Year -> (a.year ?: 0).compareTo(b.year ?: 0)
                SongSortStrategy.PlayCount -> a.playCount.compareTo(b.playCount)
                SongSortStrategy.LastPlayed -> (a.lastPlayed ?: 0L).compareTo(b.lastPlayed ?: 0L)
                SongSortStrategy.DateAdded -> a.dateAdded.compareTo(b.dateAdded)
                SongSortStrategy.FullPlays -> 0
            }
            if (asc) raw else -raw
        }
        return list.sortedWith(comparator)
    }

    private suspend fun onlineExtras(localBase: List<SongEntity>): List<SongEntity> {
        if (source == SongSource.OnDevice || !isOnlineConnected) return emptyList()
        val online = when (kind) {
            PagedQueryKind.Favorites -> accountDataSync.getAccountFavorites()
            PagedQueryKind.History -> accountDataSync.getAccountHistory()
            PagedQueryKind.Downloads -> emptyList()
        }
        if (online.isEmpty()) return emptyList()
        fun key(title: String, artist: String?) = "${title.lowercase()}|${(artist ?: "").lowercase()}"
        val seen = localBase.map { key(it.title, it.artist) }.toMutableSet()
        return online.mapNotNull { o ->
            if (seen.add(key(o.title, o.artist))) {
                o.toSongEntity().copy(isFavorite = kind == PagedQueryKind.Favorites)
            } else {
                null
            }
        }
    }

    private suspend fun load(limit: Int = PAGE_SIZE): PagedSongs = withContext(Dispatchers.IO) {
        if (kind == PagedQueryKind.Downloads) {
            val configured = settingsRepository.settings.first().onlineDownloadDir
            downloadDirs = OnlineDownloader.rememberedDirs(jsonStore, configured).toList()
        }
        val localAll = sortSongs(filteredLocalSongs())
        val extra = sortSongs(onlineExtras(localAll))
        val combined = localAll + extra
        val total = combined.size
        val totalMs = combined.sumOf { it.durationMs ?: 0L }

        if (!isPaged) {
            return@withContext PagedSongs(
                items = combined.take(limit),
                total = total,
                totalMs = totalMs,
                source = source,
            )
        }
        val maxPage = max(0, (total - 1) / PAGE_SIZE)
        page = page.coerceIn(0, maxPage)
        val start = page * PAGE_SIZE
        val items = combined.drop(start).take(PAGE_SIZE)
        PagedSongs(
            items = items,
            total = total,
            totalMs = totalMs,
            page = page,
            source = source,
        )
    }

    suspend fun loadMore() {
        val current = _state.value
        if (isPaged || current.loadingMore || current.items.size >= current.total) return
        _state.value = current.copy(loadingMore = true)
        try {
            val nextLimit = current.items.size + PAGE_SIZE
            _state.value = load(limit = nextLimit)
        } catch (_: Exception) {
            _state.value = current.copy(loadingMore = false)
        }
    }

    suspend fun refresh() {
        val loaded = _state.value.items.size.coerceAtLeast(PAGE_SIZE)
        val reqPage = page
        val reqSource = source
        val next = load(limit = max(PAGE_SIZE, loaded))
        if (disposed || reqPage != page || reqSource != source) return
        _state.value = next
    }

    suspend fun goToPage(targetPage: Int) {
        page = targetPage
        refresh()
    }

    suspend fun setSource(nextSource: SongSource) {
        if (nextSource == source) return
        source = nextSource
        page = 0
        refresh()
    }

    suspend fun fetchAll(search: String? = null): List<SongEntity> = withContext(Dispatchers.IO) {
        val local = sortSongs(filteredLocalSongs(search = search))
        val extra = if (search.isNullOrBlank()) sortSongs(onlineExtras(local)) else emptyList()
        local + extra
    }

    fun dispose() {
        disposed = true
        debounceJob?.cancel()
        scope.cancel()
    }
}
