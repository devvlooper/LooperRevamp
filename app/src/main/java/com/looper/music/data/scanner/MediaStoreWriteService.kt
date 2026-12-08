package com.looper.music.data.scanner

import android.app.RecoverableSecurityException
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.IntentSender
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import com.looper.music.data.db.AlbumDao
import com.looper.music.data.db.AlbumEntity
import com.looper.music.data.db.ArtistDao
import com.looper.music.data.db.ArtistEntity
import com.looper.music.data.db.PlaylistDao
import com.looper.music.data.db.SongDao
import com.looper.music.data.db.SongEntity
import com.looper.music.playback.LrcParser
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import org.jaudiotagger.tag.images.ArtworkFactory
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Handles scoped-storage audio tag writing, file renaming, and single/batch
 * deletion across Android 10–15 (`minSdk 29`+) with system consent prompts
 * (`RecoverableSecurityException` on API 29, `MediaStore.createWriteRequest` /
 * `createDeleteRequest` on API 30+) and keeps Room in sync.
 */
@Singleton
class MediaStoreWriteService @Inject constructor(
    @ApplicationContext private val context: Context,
    private val songDao: SongDao,
    private val albumDao: AlbumDao,
    private val artistDao: ArtistDao,
    private val playlistDao: PlaylistDao,
) {
    private val consentMutex = Mutex()
    private var pendingConsent: CompletableDeferred<Boolean>? = null

    private val _consentRequests = MutableSharedFlow<IntentSender>(extraBufferCapacity = 1)
    val consentRequests: SharedFlow<IntentSender> = _consentRequests.asSharedFlow()

    /**
     * Called by `MainActivity` when the system consent launcher completes
     * (`RESULT_OK` -> `true`, cancelled/denied -> `false`).
     */
    fun onConsentResult(granted: Boolean) {
        pendingConsent?.complete(granted)
    }

    /**
     * Writes metadata tags (and optional cover art from [newArtworkPath]) into
     * [song]'s audio file via `jaudiotagger`, requests scoped-storage write
     * consent if needed, triggers `MediaScannerConnection`, and updates Room.
     */
    suspend fun writeMediaTags(
        song: SongEntity,
        title: String? = null,
        artist: String? = null,
        album: String? = null,
        genre: String? = null,
        year: Int? = null,
        lyrics: String? = null,
        newArtworkPath: String? = null,
    ): Boolean = withContext(Dispatchers.IO) {
        if (song.isRemote) return@withContext false
        val file = File(song.path)
        if (!file.exists()) return@withContext false

        fun applyTags() {
            val audioFile = AudioFileIO.read(file)
            val tag = audioFile.tagOrCreateAndSetDefault
            title?.takeIf { it.isNotBlank() }?.let { tag.setField(FieldKey.TITLE, it) }
            artist?.takeIf { it.isNotBlank() }?.let { tag.setField(FieldKey.ARTIST, it) }
            album?.takeIf { it.isNotBlank() }?.let { tag.setField(FieldKey.ALBUM, it) }
            genre?.takeIf { it.isNotBlank() }?.let { tag.setField(FieldKey.GENRE, it) }
            if (year != null && year > 0) {
                tag.setField(FieldKey.YEAR, year.toString())
            }
            if (lyrics != null) {
                val cleanLyrics = (LrcParser.stripSourceTag(lyrics) ?: lyrics).trim()
                if (cleanLyrics.isNotEmpty()) {
                    tag.setField(FieldKey.LYRICS, cleanLyrics)
                }
            }
            if (!newArtworkPath.isNullOrBlank()) {
                val artFile = File(newArtworkPath)
                if (artFile.exists() && artFile.isFile) {
                    val artwork = ArtworkFactory.createArtworkFromFile(artFile)
                    tag.deleteArtworkField()
                    tag.setField(artwork)
                }
            }
            audioFile.commit()
        }

        val written = try {
            applyTags()
            true
        } catch (e: Exception) {
            if (!isPermissionError(e)) {
                Log.e(TAG, "Failed to write tags for ${song.path}", e)
                false
            } else {
                val uri = resolveAudioUri(song.path)
                if (uri == null) {
                    false
                } else {
                    val granted = requestWriteConsentForUri(uri)
                    if (granted) {
                        runCatching { applyTags() }
                            .onFailure { Log.e(TAG, "Retry write tags failed for ${song.path}", it) }
                            .isSuccess
                    } else {
                        false
                    }
                }
            }
        }

        if (!written) return@withContext false

        scanFile(song.path)

        val finalTitle = title?.takeIf { it.isNotBlank() } ?: song.title
        val finalArtist = artist?.takeIf { it.isNotBlank() } ?: song.artist
        val finalAlbum = album?.takeIf { it.isNotBlank() } ?: song.album
        val finalGenre = genre?.takeIf { it.isNotBlank() } ?: song.genre
        val finalYear = year?.takeIf { it > 0 } ?: song.year
        val finalLyrics = lyrics ?: song.lyrics
        val finalArt = newArtworkPath?.takeIf { it.isNotBlank() && File(it).exists() } ?: song.artPath

        songDao.updateMetadata(
            songId = song.id,
            title = finalTitle,
            artist = finalArtist,
            album = finalAlbum,
            genre = finalGenre,
            year = finalYear,
            lyrics = finalLyrics,
            artPath = finalArt,
        )

        if (!finalAlbum.isNullOrBlank()) {
            albumDao.upsertAllByName(
                listOf(
                    AlbumEntity(
                        name = finalAlbum,
                        artist = finalArtist,
                        artPath = finalArt,
                        year = finalYear,
                        dateAdded = song.dateAdded,
                    )
                )
            )
        }
        albumDao.deleteOrphans()
        syncArtistsAfterChange()
        true
    }

    /**
     * Renames the audio file at [path] to [newFileName] (including extension)
     * via MediaStore (with scoped-storage write consent fallback) or direct
     * filesystem rename when unindexed, then updates Room song & playlist paths.
     */
    suspend fun renameMediaFile(path: String, newFileName: String): String? = withContext(Dispatchers.IO) {
        val cleanName = newFileName.trim()
        if (cleanName.isEmpty()) return@withContext null

        val uri = resolveAudioUri(path)
        val newPath = if (uri == null) {
            runCatching {
                val src = File(path)
                val dst = File(src.parentFile, cleanName)
                if (src.renameTo(dst)) dst.absolutePath else null
            }.getOrNull()
        } else {
            fun doRename(): String? {
                val values = ContentValues().apply {
                    put(MediaStore.Audio.Media.DISPLAY_NAME, cleanName)
                }
                context.contentResolver.update(uri, values, null, null)
                val queried = context.contentResolver.query(
                    uri,
                    arrayOf(MediaStore.Audio.Media.DATA),
                    null,
                    null,
                    null,
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val col = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
                        if (col != -1) cursor.getString(col) else null
                    } else {
                        null
                    }
                }
                return queried ?: File(File(path).parentFile, cleanName).absolutePath
            }

            try {
                doRename()
            } catch (rse: RecoverableSecurityException) {
                val granted = requestConsent(rse.userAction.actionIntent.intentSender)
                if (granted) runCatching { doRename() }.getOrNull() else null
            } catch (se: SecurityException) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val granted = requestWriteConsentForUri(uri)
                    if (granted) runCatching { doRename() }.getOrNull() else null
                } else {
                    Log.e(TAG, "Rename security failure for $path", se)
                    null
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to rename $path", e)
                null
            }
        }

        if (newPath.isNullOrBlank()) return@withContext null

        scanFile(newPath)
        if (newPath != path) {
            songDao.updatePath(path, newPath)
            playlistDao.replaceSongPath(path, newPath)
        }
        newPath
    }

    /**
     * Deletes a single audio file and updates Room.
     */
    suspend fun deleteMediaFile(path: String): Boolean =
        deleteMediaFiles(listOf(path))

    /**
     * Deletes all audio files in [paths] using `MediaStore.createDeleteRequest`
     * (API 30+ batch consent sheet) or per-file `RecoverableSecurityException`
     * (API 29), removes deleted tracks from Room + playlists, and prunes
     * orphaned albums and artists.
     *
     * Returns `true` if every requested path was deleted.
     */
    suspend fun deleteMediaFiles(paths: List<String>): Boolean =
        deleteMediaFilesBatch(paths).isEmpty()

    /**
     * Attempts to delete all [paths] and returns any paths that were NOT deleted
     * (e.g. if the user dismissed the system consent dialog).
     */
    suspend fun deleteMediaFilesBatch(paths: List<String>): List<String> = withContext(Dispatchers.IO) {
        if (paths.isEmpty()) return@withContext emptyList()

        val deletedPaths = linkedSetOf<String>()
        val remainingPaths = linkedSetOf<String>()

        val uriByPath = linkedMapOf<String, Uri>()
        for (path in paths.distinct()) {
            val uri = resolveAudioUri(path)
            if (uri != null) {
                uriByPath[path] = uri
            } else {
                val ok = runCatching {
                    val f = File(path)
                    !f.exists() || f.delete()
                }.getOrDefault(false)
                if (ok) deletedPaths += path else remainingPaths += path
            }
        }

        if (uriByPath.isNotEmpty()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val batchOk = runCatching {
                    val pi = MediaStore.createDeleteRequest(
                        context.contentResolver,
                        uriByPath.values.toList(),
                    )
                    requestConsent(pi.intentSender)
                }.getOrElse { e ->
                    Log.e(TAG, "createDeleteRequest failed", e)
                    false
                }
                if (batchOk) {
                    for ((filePath, _) in uriByPath) {
                        if (!File(filePath).exists()) {
                            deletedPaths += filePath
                        } else {
                            remainingPaths += filePath
                        }
                    }
                } else {
                    remainingPaths += uriByPath.keys
                }
            } else {
                for ((filePath, uri) in uriByPath) {
                    val ok = try {
                        context.contentResolver.delete(uri, null, null) > 0 || !File(filePath).exists()
                    } catch (rse: RecoverableSecurityException) {
                        val granted = requestConsent(rse.userAction.actionIntent.intentSender)
                        if (granted) {
                            runCatching {
                                context.contentResolver.delete(uri, null, null) > 0 || !File(filePath).exists()
                            }.getOrDefault(false)
                        } else {
                            false
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "Failed to delete $filePath", e)
                        false
                    }
                    if (ok) deletedPaths += filePath else remainingPaths += filePath
                }
            }
        }

        if (deletedPaths.isNotEmpty()) {
            for (chunk in deletedPaths.toList().chunked(500)) {
                songDao.deleteByPaths(chunk)
            }
            playlistDao.removeSongPaths(deletedPaths)
            albumDao.deleteOrphans()
            syncArtistsAfterChange()
        }

        remainingPaths.toList()
    }

    private suspend fun requestWriteConsentForUri(uri: Uri): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val pi = runCatching {
                MediaStore.createWriteRequest(context.contentResolver, listOf(uri))
            }.getOrNull() ?: return false
            return requestConsent(pi.intentSender)
        }
        return try {
            context.contentResolver.update(uri, ContentValues(), null, null)
            true
        } catch (rse: RecoverableSecurityException) {
            requestConsent(rse.userAction.actionIntent.intentSender)
        } catch (e: Exception) {
            Log.e(TAG, "Failed requesting API 29 write consent for $uri", e)
            false
        }
    }

    private suspend fun requestConsent(intentSender: IntentSender): Boolean = consentMutex.withLock {
        if (_consentRequests.subscriptionCount.value == 0) {
            Log.w(TAG, "No collector attached to consentRequests; cannot prompt user.")
            return@withLock false
        }
        val deferred = CompletableDeferred<Boolean>()
        pendingConsent = deferred
        if (!_consentRequests.tryEmit(intentSender)) {
            _consentRequests.emit(intentSender)
        }
        try {
            withTimeoutOrNull(CONSENT_TIMEOUT_MS) { deferred.await() } ?: false
        } finally {
            if (pendingConsent === deferred) pendingConsent = null
        }
    }

    private suspend fun syncArtistsAfterChange() {
        val songs = songDao.getAllSongs()
        val splitter = ArtistNames.fromTags(songs.map { it.artist })
        val wanted = linkedMapOf<String, Pair<String, String?>>()
        for (song in songs) {
            val validArt = song.artPath?.takeIf { it.isNotBlank() && File(it).exists() }
            for (name in splitter.namesFor(song.artist, song.title)) {
                val key = name.lowercase()
                val existing = wanted[key]
                if (existing == null) {
                    wanted[key] = name to validArt
                } else if (existing.second == null && validArt != null) {
                    wanted[key] = existing.first to validArt
                }
            }
        }

        val existingArtists = artistDao.getAll()
        val toDelete = mutableListOf<Long>()
        val toUpdate = mutableListOf<ArtistEntity>()
        for (artist in existingArtists) {
            val entry = wanted.remove(artist.name.lowercase())
            if (entry == null) {
                toDelete += artist.id
            } else {
                val hasValidArt = !artist.artPath.isNullOrBlank() && File(artist.artPath).exists()
                val newArt = entry.second
                if (!hasValidArt && !newArt.isNullOrBlank()) {
                    toUpdate += artist.copy(artPath = newArt)
                }
            }
        }
        val toInsert = wanted.values.map { (name, art) ->
            ArtistEntity(name = name, artPath = art)
        }
        if (toDelete.isNotEmpty()) {
            for (chunk in toDelete.chunked(500)) artistDao.deleteByIds(chunk)
        }
        if (toUpdate.isNotEmpty()) artistDao.updateAll(toUpdate)
        if (toInsert.isNotEmpty()) artistDao.insertIgnore(toInsert)
    }

    private fun resolveAudioUri(path: String): Uri? {
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }
        return runCatching {
            context.contentResolver.query(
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
    }

    private fun scanFile(path: String) {
        runCatching {
            MediaScannerConnection.scanFile(context, arrayOf(path), null) { _, _ -> }
        }
    }

    private fun isPermissionError(e: Throwable?): Boolean {
        var cur = e
        var depth = 0
        while (cur != null && depth < 6) {
            if (cur is SecurityException) return true
            val msg = cur.message
            if (msg != null && (msg.contains("EACCES", ignoreCase = true) ||
                    msg.contains("Permission denied", ignoreCase = true))
            ) {
                return true
            }
            cur = cur.cause
            depth++
        }
        return false
    }

    companion object {
        private const val TAG = "MediaStoreWriteService"
        private const val CONSENT_TIMEOUT_MS = 120_000L
    }
}
