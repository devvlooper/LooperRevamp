package com.looper.music.ui.screens.library

import android.content.Context
import com.looper.music.data.db.PlaylistDao
import com.looper.music.data.db.PlaylistEntity
import com.looper.music.data.db.SongEntity
import com.looper.music.features.online.OnlinePlayback
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 1:1 port of `PlaylistService` (`lib/features/playlists/data/services/playlist_service.dart`).
 */
@Singleton
class PlaylistService @Inject constructor(
    @ApplicationContext private val context: Context,
    private val playlistDao: PlaylistDao,
    private val onlinePlayback: OnlinePlayback,
) {
    suspend fun addSongToPlaylist(playlist: PlaylistEntity, song: SongEntity) = withContext(Dispatchers.IO) {
        if (song.path in playlist.songPaths) return@withContext
        // A playlist stores paths; an online song needs its row to be shown.
        onlinePlayback.persist(listOf(song))
        val updatedPaths = playlist.songPaths + song.path
        playlistDao.update(
            playlist.copy(
                songPaths = updatedPaths,
                dateModified = System.currentTimeMillis(),
            ),
        )
    }

    /**
     * Creates a playlist called [name] already holding [songs], in one write.
     * Duplicate songs are kept once, in their first position.
     */
    suspend fun createWithSongs(name: String, songs: List<SongEntity>): PlaylistEntity = withContext(Dispatchers.IO) {
        onlinePlayback.persist(songs)
        val now = System.currentTimeMillis()
        val uniquePaths = songs.map { it.path }.distinct()
        val playlist = PlaylistEntity(
            name = name,
            songPaths = uniquePaths,
            dateCreated = now,
            dateModified = now,
        )
        val id = playlistDao.upsert(playlist)
        playlist.copy(id = id)
    }

    /**
     * Bulk form of [addSongToPlaylist] for multi-select: one write for the whole batch.
     */
    suspend fun addSongsToPlaylist(playlist: PlaylistEntity, songs: List<SongEntity>) = withContext(Dispatchers.IO) {
        val existing = playlist.songPaths.toMutableSet()
        val newPaths = songs.map { it.path }.filter { existing.add(it) }
        if (newPaths.isEmpty()) return@withContext
        onlinePlayback.persist(songs)
        val updatedPaths = playlist.songPaths + newPaths
        playlistDao.update(
            playlist.copy(
                songPaths = updatedPaths,
                dateModified = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun removeSongFromPlaylist(playlist: PlaylistEntity, song: SongEntity) = withContext(Dispatchers.IO) {
        val updatedPaths = playlist.songPaths.filterNot { it == song.path }
        playlistDao.update(
            playlist.copy(
                songPaths = updatedPaths,
                dateModified = System.currentTimeMillis(),
            ),
        )
    }

    /**
     * Moves the song at [oldIndex] to [newIndex] within [playlist]'s order.
     */
    suspend fun reorderSong(playlist: PlaylistEntity, oldIndex: Int, newIndex: Int) = withContext(Dispatchers.IO) {
        if (oldIndex < 0 || oldIndex >= playlist.songPaths.size) return@withContext
        var targetIndex = newIndex
        if (targetIndex > oldIndex) targetIndex -= 1
        targetIndex = targetIndex.coerceIn(0, (playlist.songPaths.size - 1).coerceAtLeast(0))

        val updatedPaths = playlist.songPaths.toMutableList()
        val path = updatedPaths.removeAt(oldIndex)
        updatedPaths.add(targetIndex, path)

        playlistDao.update(
            playlist.copy(
                songPaths = updatedPaths,
                dateModified = System.currentTimeMillis(),
            ),
        )
    }

    /**
     * Sets [playlist]'s cover to a copy of [sourcePath], or back to song covers when null.
     * A fresh file name each time so image caches never show the old one.
     */
    suspend fun setCover(playlist: PlaylistEntity, sourcePath: String?): Boolean = withContext(Dispatchers.IO) {
        var newPath: String? = null
        if (sourcePath != null) {
            try {
                val dir = File(context.filesDir, "playlist_covers")
                if (!dir.exists()) dir.mkdirs()
                val sourceFile = File(sourcePath)
                val ext = sourceFile.extension.let { if (it.isEmpty()) ".jpg" else ".$it" }
                val destFile = File(dir, "${playlist.id}_${System.currentTimeMillis()}$ext")
                sourceFile.copyTo(destFile, overwrite = true)
                newPath = destFile.absolutePath
            } catch (_: Exception) {
                return@withContext false
            }
        }
        val old = playlist.coverPath
        playlistDao.updateCoverPath(playlist.id, newPath, System.currentTimeMillis())
        deleteCoverFile(old)
        true
    }

    suspend fun deleteCoverFile(path: String?) = withContext(Dispatchers.IO) {
        if (path == null) return@withContext
        try {
            File(path).delete()
        } catch (_: Exception) {
        }
    }
}
