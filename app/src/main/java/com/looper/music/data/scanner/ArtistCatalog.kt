package com.looper.music.data.scanner

import com.looper.music.data.db.ArtistDao
import com.looper.music.data.db.ArtistEntity
import com.looper.music.data.db.SongDao
import com.looper.music.data.db.SongEntity
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps the Room `artists` table in sync with all credited artists across
 * [SongEntity] rows using [ArtistNames] (preserving `artistImageLocked` and
 * `artistImageUrl`).
 */
@Singleton
class ArtistCatalog @Inject constructor(
    private val songDao: SongDao,
    private val artistDao: ArtistDao,
) {
    private val syncMutex = Mutex()

    @Volatile
    private var cachedNames: ArtistNames? = null

    /**
     * Returns the current [ArtistNames] splitter for the library, building it
     * from all song artist tags on first use and refreshing on every [sync].
     */
    suspend fun names(): ArtistNames {
        cachedNames?.let { return it }
        val songs = songDao.getAllSongs()
        return ArtistNames.fromTags(songs.map { it.artist }).also { cachedNames = it }
    }

    /**
     * Rebuilds/syncs [ArtistEntity] rows from all [SongEntity] rows.
     *
     * Adds an entry for every credited artist, removes entries that no remaining
     * song credits, updates missing/broken `artPath` from enriched songs, and
     * strictly preserves `artistImageLocked` and `artistImageUrl`.
     */
    suspend fun sync() = syncMutex.withLock {
        val songs = songDao.getAllSongs()
        val splitter = ArtistNames.fromTags(songs.map { it.artist })
        cachedNames = splitter

        // Lower-cased artist key -> (first-seen display name, first usable artPath).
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
        val toDeleteIds = mutableListOf<Long>()
        val toUpdate = mutableListOf<ArtistEntity>()

        for (artist in existingArtists) {
            val entry = wanted.remove(artist.name.lowercase())
            if (entry == null) {
                toDeleteIds += artist.id
            } else {
                val hasValidArt = !artist.artPath.isNullOrBlank() && File(artist.artPath).exists()
                val newArt = entry.second
                if (!hasValidArt && !newArt.isNullOrBlank()) {
                    // Preserves artistImageUrl and artistImageLocked automatically via copy().
                    toUpdate += artist.copy(artPath = newArt)
                }
            }
        }

        val toInsert = wanted.values.map { (name, artPath) ->
            ArtistEntity(
                name = name,
                artPath = artPath,
                artistImageUrl = null,
                artistImageLocked = false,
            )
        }

        if (toDeleteIds.isNotEmpty()) {
            for (chunk in toDeleteIds.chunked(500)) {
                artistDao.deleteByIds(chunk)
            }
        }
        if (toUpdate.isNotEmpty()) {
            artistDao.updateAll(toUpdate)
        }
        if (toInsert.isNotEmpty()) {
            artistDao.insertIgnore(toInsert)
        }
    }

    /**
     * All songs in the library that credit [artistName] (solo, collaborative, or featured).
     */
    suspend fun songsFor(artistName: String): List<SongEntity> {
        val songs = songDao.getAllSongs()
        if (artistName == ArtistNames.UNKNOWN) {
            return songs.filter { ArtistNames.isUnknown(it.artist) }
        }
        val splitter = names()
        return songs.filter { splitter.credits(it.artist, it.title, artistName) }
    }

    /**
     * All artists credited on [song], main artists first.
     */
    suspend fun namesForSong(song: SongEntity): List<String> =
        names().namesFor(song.artist, song.title)

    /**
     * Stored [ArtistEntity] matching [name] (case-insensitive), or null.
     */
    suspend fun find(name: String): ArtistEntity? = artistDao.getByName(name)
}
