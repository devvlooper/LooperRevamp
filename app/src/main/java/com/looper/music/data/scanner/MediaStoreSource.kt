package com.looper.music.data.scanner

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

data class MediaStoreItem(
    val id: Long,
    val contentUri: Uri,
    val path: String,
    val title: String?,
    val artist: String?,
    val album: String?,
    val durationMs: Long,
    val sizeBytes: Long,
    val year: Int?,
    val trackNumber: Int?,
    val genre: String?,
    val dateAddedMs: Long,
)

/**
 * MediaStore audio query source with a 15-second memoization cache and API 30+
 * [MediaStore.Audio.Media.GENRE] support.
 */
@Singleton
class MediaStoreSource @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val cacheMutex = Mutex()
    private var cachedItems: List<MediaStoreItem>? = null
    private var cachedFlag: Boolean? = null
    private var cachedAtMs: Long = 0L

    fun invalidateCache() {
        cachedItems = null
        cachedFlag = null
        cachedAtMs = 0L
    }

    suspend fun query(
        includeSystemAndMessagingAudio: Boolean = false,
        minDurationMs: Long = 0L,
        minSizeBytes: Long = 0L,
    ): List<MediaStoreItem> = cacheMutex.withLock {
        val now = System.currentTimeMillis()
        val cached = cachedItems
        if (cached != null &&
            cachedFlag == includeSystemAndMessagingAudio &&
            (now - cachedAtMs) < CACHE_TTL_MS
        ) {
            return@withLock cached
        }

        val items = withContext(Dispatchers.IO) {
            queryInternal(
                minDurationMs = minDurationMs,
                minSizeBytes = minSizeBytes,
                includeSystemAndMessagingAudio = includeSystemAndMessagingAudio,
            )
        }
        cachedItems = items
        cachedFlag = includeSystemAndMessagingAudio
        cachedAtMs = System.currentTimeMillis()
        items
    }

    private fun queryInternal(
        minDurationMs: Long,
        minSizeBytes: Long,
        includeSystemAndMessagingAudio: Boolean,
    ): List<MediaStoreItem> {
        val audioList = mutableListOf<MediaStoreItem>()
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }

        val baseProjection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.YEAR,
            MediaStore.Audio.Media.TRACK,
            MediaStore.Audio.Media.DATE_ADDED,
        )
        val projection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            baseProjection + MediaStore.Audio.Media.GENRE
        } else {
            baseProjection
        }

        val categorySelection = if (includeSystemAndMessagingAudio) {
            "1 = 1"
        } else {
            """
            (${MediaStore.Audio.Media.IS_MUSIC} != 0 OR ${MediaStore.Audio.Media.IS_MUSIC} IS NULL)
            AND ${MediaStore.Audio.Media.IS_RINGTONE} = 0
            AND ${MediaStore.Audio.Media.IS_NOTIFICATION} = 0
            AND ${MediaStore.Audio.Media.IS_ALARM} = 0
            """.trimIndent()
        }

        val selection = """
            ($categorySelection)
            AND (${MediaStore.Audio.Media.DURATION} >= ? OR ${MediaStore.Audio.Media.DURATION} IS NULL)
            AND (${MediaStore.Audio.Media.SIZE} >= ? OR ${MediaStore.Audio.Media.SIZE} IS NULL)
        """.trimIndent()
        val selectionArgs = arrayOf(minDurationMs.toString(), minSizeBytes.toString())

        runCatching {
            context.contentResolver.query(
                collection,
                projection,
                selection,
                selectionArgs,
                "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC",
            )?.use { cursor ->
                val idCol = cursor.getColumnIndex(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndex(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndex(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM)
                val durationCol = cursor.getColumnIndex(MediaStore.Audio.Media.DURATION)
                val sizeCol = cursor.getColumnIndex(MediaStore.Audio.Media.SIZE)
                val pathCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
                val yearCol = cursor.getColumnIndex(MediaStore.Audio.Media.YEAR)
                val trackCol = cursor.getColumnIndex(MediaStore.Audio.Media.TRACK)
                val dateAddedCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATE_ADDED)
                val genreCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.GENRE)
                } else {
                    -1
                }

                while (cursor.moveToNext()) {
                    val path = if (pathCol != -1) cursor.getString(pathCol) else null
                    if (path.isNullOrBlank()) continue
                    if (StorageAccess.isIgnoredScanPath(path, includeSystemAndMessagingAudio)) continue
                    if (!StorageAccess.isSupportedExtension(path)) continue
                    if (!File(path).exists()) continue

                    val id = if (idCol != -1) cursor.getLong(idCol) else -1L
                    val contentUri = if (id >= 0L) {
                        ContentUris.withAppendedId(collection, id)
                    } else {
                        collection
                    }

                    val title = if (titleCol != -1) cursor.getString(titleCol)?.takeIf { it.isNotBlank() } else null
                    val artist = if (artistCol != -1) {
                        cursor.getString(artistCol)?.takeIf { it.isNotBlank() && it != "<unknown>" }
                    } else null
                    val album = if (albumCol != -1) {
                        cursor.getString(albumCol)?.takeIf { it.isNotBlank() && it != "<unknown>" }
                    } else null
                    val durationMs = if (durationCol != -1) cursor.getLong(durationCol) else 0L
                    val sizeBytes = if (sizeCol != -1) cursor.getLong(sizeCol) else 0L
                    val year = if (yearCol != -1) cursor.getInt(yearCol).takeIf { it > 0 } else null
                    val trackNumber = if (trackCol != -1) cursor.getInt(trackCol).takeIf { it > 0 } else null
                    val dateAddedSec = if (dateAddedCol != -1) cursor.getLong(dateAddedCol) else 0L
                    val dateAddedMs = if (dateAddedSec > 0L) dateAddedSec * 1000L else System.currentTimeMillis()
                    val genre = if (genreCol != -1) cursor.getString(genreCol)?.takeIf { it.isNotBlank() } else null

                    audioList += MediaStoreItem(
                        id = id,
                        contentUri = contentUri,
                        path = path,
                        title = title,
                        artist = artist,
                        album = album,
                        durationMs = durationMs,
                        sizeBytes = sizeBytes,
                        year = year,
                        trackNumber = trackNumber,
                        genre = genre,
                        dateAddedMs = dateAddedMs,
                    )
                }
            }
        }.onFailure { e ->
            Log.e(TAG, "Failed querying MediaStore audio", e)
        }
        return audioList
    }

    /**
     * Resolves a local file [path] to its MediaStore [Uri] using the `DATA` column.
     */
    fun resolveAudioUri(path: String): Uri? {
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

    companion object {
        private const val TAG = "MediaStoreSource"
        private const val CACHE_TTL_MS = 15_000L
    }
}
