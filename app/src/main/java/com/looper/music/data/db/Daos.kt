package com.looper.music.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SongDao {
    @Query("SELECT * FROM songs ORDER BY title COLLATE NOCASE ASC")
    fun observeAllSongs(): Flow<List<SongEntity>>

    @Query("SELECT * FROM songs WHERE path NOT LIKE 'yt:%' AND path NOT LIKE 'src:%' ORDER BY title COLLATE NOCASE ASC")
    fun observeLocalSongs(): Flow<List<SongEntity>>

    @Query("SELECT * FROM songs WHERE isFavorite = 1 ORDER BY title COLLATE NOCASE ASC")
    fun observeFavorites(): Flow<List<SongEntity>>

    @Query("SELECT * FROM songs WHERE lastPlayed IS NOT NULL ORDER BY lastPlayed DESC LIMIT :limit")
    fun observeRecentlyPlayed(limit: Int = 30): Flow<List<SongEntity>>

    @Query("SELECT * FROM songs WHERE album = :album ORDER BY trackNumber ASC, title COLLATE NOCASE ASC")
    fun observeByAlbum(album: String): Flow<List<SongEntity>>

    @Query("SELECT * FROM songs WHERE genre = :genre ORDER BY title COLLATE NOCASE ASC")
    fun observeByGenre(genre: String): Flow<List<SongEntity>>

    @Query("SELECT COUNT(*) FROM songs WHERE needsEnrichment = 1")
    fun observePendingEnrichmentCount(): Flow<Int>

    @Query(
        """
        SELECT * FROM songs
        WHERE title LIKE '%' || :query || '%'
           OR COALESCE(artist, '') LIKE '%' || :query || '%'
           OR COALESCE(album, '') LIKE '%' || :query || '%'
           OR COALESCE(lyrics, '') LIKE '%' || :query || '%'
        ORDER BY title COLLATE NOCASE ASC
        """
    )
    fun searchSongs(query: String): Flow<List<SongEntity>>

    @Query(
        """
        SELECT songs.* FROM songs
        JOIN songs_fts ON songs.rowid = songs_fts.rowid
        WHERE songs_fts MATCH :ftsQuery
        ORDER BY songs.title COLLATE NOCASE ASC
        """
    )
    fun searchSongsFts(ftsQuery: String): Flow<List<SongEntity>>

    @Query("SELECT * FROM songs WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): SongEntity?

    @Query("SELECT * FROM songs WHERE path = :path LIMIT 1")
    suspend fun getByPath(path: String): SongEntity?

    @Query("SELECT * FROM songs WHERE path IN (:paths)")
    suspend fun getByPaths(paths: List<String>): List<SongEntity>

    @Query("SELECT * FROM songs WHERE LOWER(title) = LOWER(:title) AND LOWER(COALESCE(artist, '')) = LOWER(COALESCE(:artist, '')) LIMIT 1")
    suspend fun findByTitleAndArtist(title: String, artist: String?): SongEntity?

    @Query("SELECT * FROM songs ORDER BY title COLLATE NOCASE ASC")
    suspend fun getAllSongs(): List<SongEntity>

    @Query("SELECT * FROM songs WHERE path NOT LIKE 'yt:%' AND path NOT LIKE 'src:%' ORDER BY title COLLATE NOCASE ASC")
    suspend fun getLocalSongs(): List<SongEntity>

    @Query("SELECT path FROM songs WHERE path NOT LIKE 'yt:%' AND path NOT LIKE 'src:%'")
    suspend fun getAllLocalPaths(): List<String>

    @Query("SELECT * FROM songs WHERE needsEnrichment = 1")
    suspend fun getPendingEnrichment(): List<SongEntity>

    @Query("SELECT * FROM songs WHERE needsEnrichment = 0 AND (genre IS NULL OR genre = '')")
    suspend fun getMissingGenre(): List<SongEntity>

    @Query("SELECT * FROM songs WHERE needsEnrichment = 0 AND (durationMs IS NULL OR durationMs <= 0)")
    suspend fun getMissingDuration(): List<SongEntity>

    @Query("SELECT * FROM songs WHERE (artPath IS NULL OR artPath = '') AND path NOT LIKE 'yt:%' AND path NOT LIKE 'src:%'")
    suspend fun getMissingArt(): List<SongEntity>

    @Query("SELECT COUNT(*) FROM songs")
    suspend fun count(): Int

    @Query("SELECT COUNT(*) FROM songs WHERE path LIKE :prefix || '%' OR path = :exactPath")
    suspend fun countUnderFolder(prefix: String, exactPath: String): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(songs: List<SongEntity>): List<Long>

    @Update
    suspend fun update(song: SongEntity)

    @Update
    suspend fun updateAll(songs: List<SongEntity>)

    @Transaction
    suspend fun upsertPreservingIds(songs: List<SongEntity>) {
        if (songs.isEmpty()) return
        val existingByPath = mutableMapOf<String, SongEntity>()
        for (chunk in songs.map { it.path }.chunked(500)) {
            for (row in getByPaths(chunk)) {
                existingByPath[row.path] = row
            }
        }
        val toInsert = mutableListOf<SongEntity>()
        val toUpdate = mutableListOf<SongEntity>()
        for (song in songs) {
            val existing = existingByPath[song.path]
            if (existing != null) {
                toUpdate += song.copy(id = existing.id)
            } else {
                toInsert += song
            }
        }
        if (toInsert.isNotEmpty()) insertIgnore(toInsert)
        if (toUpdate.isNotEmpty()) updateAll(toUpdate)
    }

    @Query("UPDATE songs SET isFavorite = :favorite WHERE id = :songId")
    suspend fun setFavorite(songId: Long, favorite: Boolean)

    @Query("UPDATE songs SET isFavorite = :favorite WHERE path = :path")
    suspend fun setFavoriteByPath(path: String, favorite: Boolean)

    @Query("UPDATE songs SET lastPositionMs = :positionMs WHERE id = :songId")
    suspend fun updateLastPosition(songId: Long, positionMs: Long)

    @Query("UPDATE songs SET playCount = playCount + 1, lastPlayed = :playedAt WHERE id = :songId")
    suspend fun recordPlayStart(songId: Long, playedAt: Long)

    @Query("UPDATE songs SET totalListenedMs = totalListenedMs + :deltaMs WHERE id = :songId")
    suspend fun addListenedMs(songId: Long, deltaMs: Long)

    @Query("UPDATE songs SET artPath = :artPath WHERE id = :songId")
    suspend fun updateArtPath(songId: Long, artPath: String?)

    @Query("UPDATE songs SET lyrics = :lyrics, lyricsOffsetMs = :offsetMs WHERE id = :songId")
    suspend fun updateLyrics(songId: Long, lyrics: String?, offsetMs: Int?)

    @Query("UPDATE songs SET lyricsOffsetMs = :offsetMs WHERE id = :songId")
    suspend fun updateLyricsOffset(songId: Long, offsetMs: Int?)

    @Query("UPDATE songs SET hasCustomEqualizer = :hasCustomEqualizer, equalizerGains = :equalizerGains WHERE id = :songId")
    suspend fun updateEqualizer(songId: Long, hasCustomEqualizer: Boolean, equalizerGains: List<Double>?)

    @Query(
        """
        UPDATE songs SET
            title = :title,
            artist = :artist,
            album = :album,
            genre = :genre,
            year = :year,
            lyrics = :lyrics,
            artPath = COALESCE(:artPath, artPath)
        WHERE id = :songId
        """
    )
    suspend fun updateMetadata(
        songId: Long,
        title: String,
        artist: String?,
        album: String?,
        genre: String?,
        year: Int?,
        lyrics: String?,
        artPath: String? = null,
    )

    @Query("UPDATE songs SET path = :newPath WHERE path = :oldPath")
    suspend fun updatePath(oldPath: String, newPath: String)

    @Query("DELETE FROM songs WHERE id = :songId")
    suspend fun deleteById(songId: Long)

    @Query("DELETE FROM songs WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query("DELETE FROM songs WHERE path = :path")
    suspend fun deleteByPath(path: String)

    @Query("DELETE FROM songs WHERE path IN (:paths)")
    suspend fun deleteByPaths(paths: List<String>)

    @Query("DELETE FROM songs WHERE (path LIKE :prefix || '%' OR path = :exactPath) AND path NOT LIKE 'yt:%' AND path NOT LIKE 'src:%'")
    suspend fun deleteUnderFolder(prefix: String, exactPath: String)

    @Query("DELETE FROM songs WHERE path NOT IN (:validPaths) AND path NOT LIKE 'yt:%' AND path NOT LIKE 'src:%'")
    suspend fun deleteLocalNotIn(validPaths: List<String>)

    @Query("DELETE FROM songs WHERE path NOT LIKE 'yt:%' AND path NOT LIKE 'src:%'")
    suspend fun clearAllLocal()

    @Query("DELETE FROM songs")
    suspend fun clearAll()
}

@Dao
interface AlbumDao {
    @Query("SELECT * FROM albums ORDER BY name COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<AlbumEntity>>

    @Query("SELECT * FROM albums ORDER BY name COLLATE NOCASE ASC")
    suspend fun getAll(): List<AlbumEntity>

    @Query("SELECT * FROM albums WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): AlbumEntity?

    @Query("SELECT * FROM albums WHERE name = :name LIMIT 1")
    suspend fun getByName(name: String): AlbumEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(albums: List<AlbumEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(album: AlbumEntity): Long

    @Update
    suspend fun update(album: AlbumEntity)

    @Update
    suspend fun updateAll(albums: List<AlbumEntity>)

    @Transaction
    suspend fun upsertAllByName(albums: List<AlbumEntity>) {
        if (albums.isEmpty()) return
        val existingByName = getAll().associateBy { it.name }
        val toInsert = mutableListOf<AlbumEntity>()
        val toUpdate = mutableListOf<AlbumEntity>()
        for (album in albums) {
            val existing = existingByName[album.name]
            if (existing != null) {
                toUpdate += existing.copy(
                    artist = album.artist ?: existing.artist,
                    artPath = album.artPath ?: existing.artPath,
                    year = album.year ?: existing.year,
                    dateAdded = minOf(existing.dateAdded, album.dateAdded),
                )
            } else {
                toInsert += album
            }
        }
        if (toInsert.isNotEmpty()) insertIgnore(toInsert)
        if (toUpdate.isNotEmpty()) updateAll(toUpdate)
    }

    @Query("UPDATE albums SET artPath = :artPath WHERE name = :name AND (artPath IS NULL OR artPath = '')")
    suspend fun updateArtPathIfEmpty(name: String, artPath: String)

    @Query("UPDATE albums SET name = :name, artist = :artist, year = :year, artPath = :artPath WHERE id = :albumId")
    suspend fun updateMetadata(albumId: Long, name: String, artist: String?, year: Int?, artPath: String?)

    @Query("DELETE FROM albums WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM albums WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query("DELETE FROM albums WHERE name NOT IN (SELECT DISTINCT album FROM songs WHERE album IS NOT NULL AND album != '')")
    suspend fun deleteOrphans()

    @Query("DELETE FROM albums")
    suspend fun deleteAll()
}

@Dao
interface ArtistDao {
    @Query("SELECT * FROM artists ORDER BY name COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<ArtistEntity>>

    @Query("SELECT * FROM artists ORDER BY name COLLATE NOCASE ASC")
    suspend fun getAll(): List<ArtistEntity>

    @Query("SELECT * FROM artists WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): ArtistEntity?

    @Query("SELECT * FROM artists WHERE LOWER(name) = LOWER(:name) LIMIT 1")
    suspend fun getByName(name: String): ArtistEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(artists: List<ArtistEntity>)

    @Update
    suspend fun update(artist: ArtistEntity)

    @Update
    suspend fun updateAll(artists: List<ArtistEntity>)

    @Query("UPDATE artists SET artPath = :artPath WHERE LOWER(name) = LOWER(:name) AND (artPath IS NULL OR artPath = '')")
    suspend fun updateArtPathIfEmpty(name: String, artPath: String)

    @Query("UPDATE artists SET artistImageUrl = :imageUrl, artistImageLocked = :locked WHERE id = :artistId")
    suspend fun updateArtistImage(artistId: Long, imageUrl: String?, locked: Boolean)

    @Query("UPDATE artists SET artistImageUrl = :imageUrl WHERE id = :artistId AND artistImageLocked = 0")
    suspend fun updateArtistImageIfUnlocked(artistId: Long, imageUrl: String?)

    @Query("DELETE FROM artists WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM artists WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query("DELETE FROM artists WHERE artistImageLocked = 0")
    suspend fun deleteUnlocked()

    @Query("DELETE FROM artists")
    suspend fun deleteAll()
}

@Dao
interface PlaylistDao {
    @Query("SELECT * FROM playlists ORDER BY dateModified DESC")
    fun observeAll(): Flow<List<PlaylistEntity>>

    @Query("SELECT * FROM playlists ORDER BY name COLLATE NOCASE ASC")
    suspend fun getAll(): List<PlaylistEntity>

    @Query("SELECT * FROM playlists WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): PlaylistEntity?

    @Query("SELECT * FROM playlists WHERE name = :name LIMIT 1")
    suspend fun getByName(name: String): PlaylistEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(playlist: PlaylistEntity): Long

    @Update
    suspend fun update(playlist: PlaylistEntity)

    @Query("UPDATE playlists SET coverPath = :coverPath, dateModified = :modifiedAt WHERE id = :playlistId")
    suspend fun updateCoverPath(playlistId: Long, coverPath: String?, modifiedAt: Long = System.currentTimeMillis())

    @Query("UPDATE playlists SET lastPlayed = :playedAt WHERE id = :playlistId")
    suspend fun recordPlayed(playlistId: Long, playedAt: Long)

    @Transaction
    suspend fun replaceSongPath(oldPath: String, newPath: String) {
        val now = System.currentTimeMillis()
        for (playlist in getAll()) {
            if (oldPath in playlist.songPaths) {
                val updated = playlist.songPaths.map { if (it == oldPath) newPath else it }
                update(playlist.copy(songPaths = updated, dateModified = now))
            }
        }
    }

    @Transaction
    suspend fun removeSongPaths(removedPaths: Set<String>) {
        if (removedPaths.isEmpty()) return
        val now = System.currentTimeMillis()
        for (playlist in getAll()) {
            if (playlist.songPaths.any { it in removedPaths }) {
                val updated = playlist.songPaths.filterNot { it in removedPaths }
                update(playlist.copy(songPaths = updated, dateModified = now))
            }
        }
    }

    @Query("DELETE FROM playlists WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface PlayEventDao {
    @Query("SELECT * FROM play_events ORDER BY playedAt DESC")
    fun observeAll(): Flow<List<PlayEventEntity>>

    @Query("SELECT * FROM play_events ORDER BY playedAt DESC LIMIT :limit")
    fun observeRecent(limit: Int = 100): Flow<List<PlayEventEntity>>

    @Query("SELECT * FROM play_events ORDER BY playedAt DESC")
    suspend fun getAll(): List<PlayEventEntity>

    @Query("SELECT COUNT(*) FROM play_events")
    suspend fun count(): Int

    @Insert
    suspend fun insert(event: PlayEventEntity): Long

    @Query("UPDATE play_events SET listenedMs = listenedMs + :deltaMs WHERE id = :eventId")
    suspend fun addListenedMs(eventId: Long, deltaMs: Long)

    @Query("DELETE FROM play_events WHERE id IN (SELECT id FROM play_events ORDER BY playedAt ASC LIMIT :limit)")
    suspend fun deleteOldest(limit: Int)

    @Transaction
    suspend fun insertAndPrune(
        event: PlayEventEntity,
        maxEntries: Int = MAX_PLAY_EVENTS,
        trimCount: Int = PRUNE_BATCH_COUNT,
    ): Long {
        val id = insert(event)
        if (count() > maxEntries) {
            deleteOldest(trimCount)
        }
        return id
    }

    @Query("DELETE FROM play_events")
    suspend fun clearAll()

    companion object {
        const val MAX_PLAY_EVENTS = 20_000
        const val PRUNE_BATCH_COUNT = 500
    }
}
