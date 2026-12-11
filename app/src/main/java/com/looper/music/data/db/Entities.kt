package com.looper.music.data.db

import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

typealias Song = SongEntity
typealias Album = AlbumEntity
typealias Artist = ArtistEntity
typealias PlayEvent = PlayEventEntity
typealias Playlist = PlaylistEntity

object SongOnlineX

@Entity(
    tableName = "songs",
    indices = [
        Index(value = ["path"], unique = true),
        Index(value = ["title"]),
        Index(value = ["artist"]),
        Index(value = ["album"]),
        Index(value = ["genre"]),
        Index(value = ["dateAdded"]),
        Index(value = ["lastPlayed"]),
        Index(value = ["isFavorite"]),
        Index(value = ["playCount"]),
        Index(value = ["needsEnrichment"]),
    ],
)
data class SongEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val path: String,
    val title: String,
    val artist: String? = null,
    val album: String? = null,
    val genre: String? = null,
    val durationMs: Long? = null,
    val trackNumber: Int? = null,
    val year: Int? = null,
    val artPath: String? = null,
    val dateAdded: Long,
    val playCount: Int = 0,
    val lastPlayed: Long? = null,
    val totalListenedMs: Long = 0,
    val lastPositionMs: Long = 0,
    val isFavorite: Boolean = false,
    val lyrics: String? = null,
    val hasCustomEqualizer: Boolean = false,
    val equalizerGains: List<Double>? = null,
    val lyricsOffsetMs: Int? = null,
    val needsEnrichment: Boolean = false,
    val bitrateKbps: Int? = null,
    val sampleRateHz: Int? = null,
    val codec: String? = null,
) {
    val isOnline: Boolean get() = path.startsWith("yt:")
    val isSourced: Boolean get() = path.startsWith("src:")
    val isRemote: Boolean get() = isOnline || isSourced
    val isLocal: Boolean get() = !isRemote
    val videoId: String? get() = if (isOnline) path.removePrefix("yt:") else null
    val artworkPath: String? get() = artPath
    val filePath: String get() = path
    val bitrate: Int? get() = bitrateKbps
    val sampleRate: Int? get() = sampleRateHz
    val bitDepth: Int? get() = null
}

/**
 * Returns `true` for songs that are not local files on this device:
 * YouTube (`yt:`) and user-added sources (`src:`).
 */
fun isRemotePath(path: String): Boolean =
    path.startsWith("yt:") || path.startsWith("src:")

@Fts4(contentEntity = SongEntity::class)
@Entity(tableName = "songs_fts")
data class SongFtsEntity(
    val title: String,
    val artist: String?,
    val album: String?,
    val lyrics: String?,
)

@Entity(
    tableName = "albums",
    indices = [
        Index(value = ["name"], unique = true),
        Index(value = ["artist"]),
        Index(value = ["dateAdded"]),
    ],
)
data class AlbumEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val artist: String? = null,
    val artPath: String? = null,
    val year: Int? = null,
    val dateAdded: Long,
)

@Entity(
    tableName = "artists",
    indices = [Index(value = ["name"], unique = true)],
)
data class ArtistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val artPath: String? = null,
    val artistImageUrl: String? = null,
    val artistImageLocked: Boolean = false,
) {
    val songCount: Int get() = 0
}

@Entity(
    tableName = "play_events",
    indices = [
        Index(value = ["playedAt"]),
        Index(value = ["songId"]),
        Index(value = ["songPath"]),
    ],
)
data class PlayEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val songId: Long? = null,
    val songPath: String,
    val songTitle: String,
    val artist: String? = null,
    val album: String? = null,
    val genre: String? = null,
    val durationMs: Long? = null,
    val listenedMs: Long = 0,
    val playedAt: Long,
)

@Entity(
    tableName = "playlists",
    indices = [
        Index(value = ["name"], unique = true),
        Index(value = ["dateModified"]),
        Index(value = ["lastPlayed"]),
    ],
)
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val songPaths: List<String> = emptyList(),
    val dateCreated: Long,
    val dateModified: Long,
    val lastPlayed: Long? = null,
    val coverPath: String? = null,
) {
    val songIds: List<String> get() = songPaths
}

class LooperTypeConverters {
    private val json = Json { ignoreUnknownKeys = true }

    @TypeConverter
    fun fromStringList(value: List<String>?): String? =
        value?.let { json.encodeToString(it) }

    @TypeConverter
    fun toStringList(raw: String?): List<String>? =
        raw?.let { runCatching { json.decodeFromString<List<String>>(it) }.getOrNull() }

    @TypeConverter
    fun fromDoubleList(value: List<Double>?): String? =
        value?.let { json.encodeToString(it) }

    @TypeConverter
    fun toDoubleList(raw: String?): List<Double>? =
        raw?.let { runCatching { json.decodeFromString<List<Double>>(it) }.getOrNull() }
}
