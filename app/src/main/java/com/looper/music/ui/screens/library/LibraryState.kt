package com.looper.music.ui.screens.library

import androidx.compose.runtime.Immutable
import com.looper.music.core.defaults.SongSortStrategy
import com.looper.music.core.preferences.AppJsonStore
import com.looper.music.data.db.AlbumEntity
import com.looper.music.data.db.ArtistEntity
import com.looper.music.data.db.PlaylistEntity
import com.looper.music.data.db.SongDao
import com.looper.music.data.db.SongEntity
import com.looper.music.data.scanner.StorageAccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 1:1 port of `LibraryState` (`lib/features/library/presentation/providers/library/library_state.dart`).
 */
@Immutable
data class LibraryState(
    val isScanning: Boolean = false,
    val isInitialized: Boolean = false,
    val songs: List<SongEntity> = emptyList(),
    val previewReady: Boolean = false,
    val loadingSongs: List<SongEntity> = emptyList(),
    val previewQuickPicks: List<SongEntity> = emptyList(),
    val previewRecentlyAdded: List<SongEntity> = emptyList(),
    val totalSongCount: Int = 0,
    val artists: List<ArtistEntity> = emptyList(),
    val albums: List<AlbumEntity> = emptyList(),
    val playlists: List<PlaylistEntity> = emptyList(),
    val sortStrategy: SongSortStrategy = SongSortStrategy.DateAdded,
    val isAscending: Boolean = false,
) {
    fun copyWith(
        isScanning: Boolean = this.isScanning,
        isInitialized: Boolean = this.isInitialized,
        songs: List<SongEntity> = this.songs,
        previewReady: Boolean = this.previewReady,
        loadingSongs: List<SongEntity> = this.loadingSongs,
        previewQuickPicks: List<SongEntity> = this.previewQuickPicks,
        previewRecentlyAdded: List<SongEntity> = this.previewRecentlyAdded,
        totalSongCount: Int = this.totalSongCount,
        artists: List<ArtistEntity> = this.artists,
        albums: List<AlbumEntity> = this.albums,
        playlists: List<PlaylistEntity> = this.playlists,
        sortStrategy: SongSortStrategy = this.sortStrategy,
        isAscending: Boolean = this.isAscending,
    ): LibraryState {
        return LibraryState(
            isScanning = isScanning,
            isInitialized = isInitialized,
            songs = songs,
            previewReady = previewReady,
            loadingSongs = if (isInitialized) emptyList() else loadingSongs,
            previewQuickPicks = if (isInitialized) emptyList() else previewQuickPicks,
            previewRecentlyAdded = if (isInitialized) emptyList() else previewRecentlyAdded,
            totalSongCount = totalSongCount,
            artists = artists,
            albums = albums,
            playlists = playlists,
            sortStrategy = sortStrategy,
            isAscending = isAscending,
        )
    }
}

/**
 * 1:1 port of `QuickPicksMixed` (`library_notifier.dart:L1320`).
 */
@Immutable
data class QuickPicksMixed(
    val songs: List<SongEntity> = emptyList(),
    val suggestedPaths: Set<String> = emptySet(),
)

/**
 * 1:1 port of `ExcludedFolders` (`library_notifier.dart:L1427`).
 * Per-folder scan exclusions persisted in [AppJsonStore] under `excluded_folders`.
 */
@Singleton
class ExcludedFolders @Inject constructor(
    private val jsonStore: AppJsonStore,
    private val songDao: SongDao,
) {
    private val _folders = MutableStateFlow<List<String>>(emptyList())
    val folders: StateFlow<List<String>> = _folders.asStateFlow()

    suspend fun load() = withContext(Dispatchers.IO) {
        _folders.value = StorageAccess.loadExcludedFolders(jsonStore)
    }

    suspend fun add(folder: String) = withContext(Dispatchers.IO) {
        if (folder in _folders.value) return@withContext
        val updated = _folders.value + folder
        _folders.value = updated
        StorageAccess.saveExcludedFolders(jsonStore, updated)
        deleteSongsUnderFolder(folder)
    }

    suspend fun removeQuietly(folder: String) = withContext(Dispatchers.IO) {
        if (folder !in _folders.value) return@withContext
        val updated = _folders.value.filterNot { it == folder }
        _folders.value = updated
        StorageAccess.saveExcludedFolders(jsonStore, updated)
    }

    suspend fun mergeFrom(imported: List<String>) = withContext(Dispatchers.IO) {
        val merged = (_folders.value + imported).distinct()
        if (merged.size == _folders.value.size) return@withContext
        _folders.value = merged
        StorageAccess.saveExcludedFolders(jsonStore, merged)
    }

    private suspend fun deleteSongsUnderFolder(folder: String) {
        val prefix = if (folder.endsWith("/")) folder else "$folder/"
        val allSongs = songDao.getLocalSongs()
        val toDelete = allSongs.filter { it.path == folder || it.path.startsWith(prefix) }
        for (song in toDelete) {
            songDao.deleteById(song.id)
        }
    }
}
