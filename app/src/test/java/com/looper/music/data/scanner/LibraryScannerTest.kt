package com.looper.music.data.scanner

import com.looper.music.data.db.AlbumDao
import com.looper.music.data.db.AlbumEntity
import com.looper.music.data.db.ArtistDao
import com.looper.music.data.db.ArtistEntity
import com.looper.music.data.db.SongDao
import com.looper.music.data.db.SongEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class LibraryScannerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun twoPassScanPopulatesSongsAlbumsArtistsAndArtwork() = runBlocking {
        val musicRoot = tempFolder.newFolder("Music")
        val artDir = tempFolder.newFolder("album_art")

        // Album 1: standard folder with cover.jpg and sidecar .lrc
        val album1Dir = File(musicRoot, "IGOR").apply { mkdirs() }
        File(album1Dir, "cover.jpg").writeBytes(byteArrayOf(1, 2, 3, 4))
        val track1 = File(album1Dir, "01 - EARFQUAKE.mp3")
        writeTaggedMp3(
            file = track1,
            title = "EARFQUAKE",
            artist = "Tyler, The Creator",
            album = "IGOR",
            genre = "17", // ID3v1 code -> Rock
            year = "2019",
        )
        File(album1Dir, "01 - EARFQUAKE.lrc").writeText("[00:01.00]For real")

        // Album 2: multi-disc layout with folder.png in parent album dir
        val album2Root = File(musicRoot, "Discovery").apply { mkdirs() }
        File(album2Root, "folder.png").writeBytes(byteArrayOf(5, 6, 7, 8))
        val disc1Dir = File(album2Root, "Disc 1").apply { mkdirs() }
        val disc2Dir = File(album2Root, "Disc 2").apply { mkdirs() }
        val track2 = File(disc1Dir, "01 - One More Time.mp3")
        writeTaggedMp3(
            file = track2,
            title = "One More Time",
            artist = "Daft Punk",
            album = "Discovery",
            genre = "Electronic",
            year = "2001",
        )
        val track3 = File(disc2Dir, "02 - Aerodynamic.mp3")
        writeTaggedMp3(
            file = track3,
            title = "Aerodynamic",
            artist = "Daft Punk & Romanthony",
            album = "Discovery",
            genre = "Electronic",
            year = "2001",
        )

        // Ignored / excluded files that must NOT be scanned
        File(musicRoot, ".hidden.mp3").writeBytes(minimalMp3Frame())
        val ringtonesDir = File(musicRoot, "Ringtones").apply { mkdirs() }
        File(ringtonesDir, "ring.mp3").writeBytes(minimalMp3Frame())
        File(musicRoot, "ptt-20250101.opus").writeBytes(byteArrayOf(1, 2, 3))
        val excludedDir = File(musicRoot, "VoiceMemos").apply { mkdirs() }
        File(excludedDir, "memo.mp3").writeBytes(minimalMp3Frame())

        val songDao = FakeSongDao()
        val albumDao = FakeAlbumDao(songDao)
        val artistDao = FakeArtistDao()
        val artistCatalog = ArtistCatalog(songDao, artistDao)

        val progressSnapshots = mutableListOf<ScanProgress>()
        val result = LibraryScanner.executeTwoPassScan(
            roots = listOf(musicRoot.absolutePath),
            songDao = songDao,
            albumDao = albumDao,
            artistCatalog = artistCatalog,
            artDir = artDir,
            excludedFolders = listOf(excludedDir.absolutePath),
            includeSystemAndMessagingAudio = false,
            onProgress = { progressSnapshots += it },
            batchDelayMs = 0L,
        )

        assertEquals(3, result.songsCount)
        assertEquals(3, result.musicFolders.size)

        val songs = songDao.getAllSongs()
        assertEquals(3, songs.size)
        assertTrue(songs.all { !it.needsEnrichment })

        val earfquake = songs.first { it.title == "EARFQUAKE" }
        assertEquals("Rock", earfquake.genre)
        assertEquals(2019, earfquake.year)
        assertEquals(File(album1Dir, "cover.jpg").absolutePath, earfquake.artPath)
        assertTrue(earfquake.lyrics?.startsWith("[source:sidecar]\n") == true)

        val oneMoreTime = songs.first { it.title == "One More Time" }
        val aerodynamic = songs.first { it.title == "Aerodynamic" }
        val expectedDiscoveryArt = File(album2Root, "folder.png").absolutePath
        assertEquals(expectedDiscoveryArt, oneMoreTime.artPath)
        assertEquals(expectedDiscoveryArt, aerodynamic.artPath)

        // Verify albums were upserted with artPath populated
        val albums = albumDao.getAll()
        assertEquals(2, albums.size)
        val igorAlbum = albums.first { it.name == "IGOR" }
        assertEquals(File(album1Dir, "cover.jpg").absolutePath, igorAlbum.artPath)
        assertEquals("Tyler, The Creator", igorAlbum.artist)
        assertEquals(2019, igorAlbum.year)

        val discoveryAlbum = albums.first { it.name == "Discovery" }
        assertEquals(expectedDiscoveryArt, discoveryAlbum.artPath)
        assertTrue(discoveryAlbum.artist in setOf("Daft Punk", "Daft Punk & Romanthony"))
        assertEquals(2001, discoveryAlbum.year)

        // Verify smart artist splitting & artPath population:
        // - "Tyler, The Creator" must NOT be split on comma
        // - "Daft Punk & Romanthony" splits into "Daft Punk" and "Romanthony" because "Daft Punk" is a known solo artist
        val artists = artistDao.getAll()
        val artistNames = artists.map { it.name }.toSet()
        assertEquals(setOf("Tyler, The Creator", "Daft Punk", "Romanthony"), artistNames)
        assertTrue(artists.all { !it.artPath.isNullOrBlank() && File(it.artPath!!).exists() })
        assertTrue(progressSnapshots.isNotEmpty())
    }

    @Test
    fun folderArtworkAndGenreHelpersMatchSpec() {
        val dir = tempFolder.newFolder("AlbumDir")
        val discDir = File(dir, "CD 1").apply { mkdirs() }
        val track = File(discDir, "01.mp3").apply { writeBytes(byteArrayOf(1)) }
        val art = File(dir, "album_front.webp").apply { writeBytes(byteArrayOf(2)) }

        assertEquals(art.absolutePath, ArtworkLookup.findFolderArtwork(track.absolutePath))
        assertEquals("Blues", LibraryScanner.cleanGenre("0"))
        assertEquals("Rock", LibraryScanner.cleanGenre("(17)"))
        assertEquals("Synthpop", LibraryScanner.cleanGenre("147"))
        assertNull(LibraryScanner.cleanGenre("999"))
        assertNull(LibraryScanner.cleanGenre("<unknown>"))
    }

    private fun minimalMp3Frame(): ByteArray {
        // MPEG-1 Layer 3, 128 kbps, 44100 Hz, Padding=0 -> 417 bytes per frame.
        // Repeat 3 consecutive frames so jaudiotagger validates sync across frames.
        val singleFrame = ByteArray(417)
        singleFrame[0] = 0xFF.toByte()
        singleFrame[1] = 0xFB.toByte()
        singleFrame[2] = 0x90.toByte()
        singleFrame[3] = 0x00.toByte()
        return ByteArray(417 * 3) { i -> singleFrame[i % 417] }
    }

    private fun writeTaggedMp3(
        file: File,
        title: String,
        artist: String,
        album: String,
        genre: String,
        year: String,
    ) {
        file.writeBytes(minimalMp3Frame())
        val audioFile = AudioFileIO.read(file)
        val tag = audioFile.tagOrCreateAndSetDefault
        tag.setField(FieldKey.TITLE, title)
        tag.setField(FieldKey.ARTIST, artist)
        tag.setField(FieldKey.ALBUM, album)
        tag.setField(FieldKey.GENRE, genre)
        tag.setField(FieldKey.YEAR, year)
        audioFile.commit()
        assertNotNull(AudioFileIO.read(file).tag)
    }

    private class FakeSongDao : SongDao {
        private val rows = linkedMapOf<Long, SongEntity>()
        private val flow = MutableStateFlow<List<SongEntity>>(emptyList())
        private var nextId = 1L

        private fun emit() {
            flow.value = rows.values.sortedBy { it.title.lowercase() }
        }

        override fun observeAllSongs(): Flow<List<SongEntity>> = flow
        override fun observeLocalSongs(): Flow<List<SongEntity>> =
            flow.map { list -> list.filter { it.isLocal } }
        override fun observeFavorites(): Flow<List<SongEntity>> =
            flow.map { list -> list.filter { it.isFavorite } }
        override fun observeRecentlyPlayed(limit: Int): Flow<List<SongEntity>> =
            flow.map { list -> list.filter { it.lastPlayed != null }.sortedByDescending { it.lastPlayed }.take(limit) }
        override fun observeByAlbum(album: String): Flow<List<SongEntity>> =
            flow.map { list -> list.filter { it.album == album } }
        override fun observeByGenre(genre: String): Flow<List<SongEntity>> =
            flow.map { list -> list.filter { it.genre == genre } }
        override fun observePendingEnrichmentCount(): Flow<Int> =
            flow.map { list -> list.count { it.needsEnrichment } }
        override fun searchSongs(query: String): Flow<List<SongEntity>> = flow
        override fun searchSongsFts(ftsQuery: String): Flow<List<SongEntity>> = flow

        override suspend fun getById(id: Long): SongEntity? = rows[id]
        override suspend fun getByPath(path: String): SongEntity? = rows.values.firstOrNull { it.path == path }
        override suspend fun getByPaths(paths: List<String>): List<SongEntity> {
            val set = paths.toSet()
            return rows.values.filter { it.path in set }
        }
        override suspend fun findByTitleAndArtist(title: String, artist: String?): SongEntity? = null
        override suspend fun getAllSongs(): List<SongEntity> = rows.values.sortedBy { it.title.lowercase() }
        override suspend fun getLocalSongs(): List<SongEntity> = getAllSongs().filter { it.isLocal }
        override suspend fun getAllLocalPaths(): List<String> = getLocalSongs().map { it.path }
        override suspend fun getPendingEnrichment(): List<SongEntity> = rows.values.filter { it.needsEnrichment }
        override suspend fun getMissingGenre(): List<SongEntity> =
            rows.values.filter { !it.needsEnrichment && it.genre.isNullOrEmpty() }
        override suspend fun getMissingDuration(): List<SongEntity> =
            rows.values.filter { !it.needsEnrichment && (it.durationMs == null || it.durationMs <= 0L) }
        override suspend fun getMissingArt(): List<SongEntity> =
            rows.values.filter { it.isLocal && it.artPath.isNullOrEmpty() }
        override suspend fun count(): Int = rows.size
        override suspend fun countUnderFolder(prefix: String, exactPath: String): Int = 0

        override suspend fun insertIgnore(songs: List<SongEntity>): List<Long> {
            val ids = mutableListOf<Long>()
            for (song in songs) {
                if (rows.values.any { it.path == song.path }) {
                    ids += -1L
                } else {
                    val assignedId = if (song.id > 0L) song.id else nextId++
                    rows[assignedId] = song.copy(id = assignedId)
                    ids += assignedId
                }
            }
            emit()
            return ids
        }

        override suspend fun update(song: SongEntity) {
            rows[song.id] = song
            emit()
        }

        override suspend fun updateAll(songs: List<SongEntity>) {
            for (song in songs) {
                rows[song.id] = song
            }
            emit()
        }

        override suspend fun setFavorite(songId: Long, favorite: Boolean) {}
        override suspend fun setFavoriteByPath(path: String, favorite: Boolean) {}
        override suspend fun updateLastPosition(songId: Long, positionMs: Long) {}
        override suspend fun recordPlayStart(songId: Long, playedAt: Long) {}
        override suspend fun addListenedMs(songId: Long, deltaMs: Long) {}
        override suspend fun updateArtPath(songId: Long, artPath: String?) {}
        override suspend fun updateLyrics(songId: Long, lyrics: String?, offsetMs: Int?) {}
        override suspend fun updateLyricsOffset(songId: Long, offsetMs: Int?) {}
        override suspend fun updateEqualizer(songId: Long, hasCustomEqualizer: Boolean, equalizerGains: List<Double>?) {}
        override suspend fun updateMetadata(
            songId: Long,
            title: String,
            artist: String?,
            album: String?,
            genre: String?,
            year: Int?,
            lyrics: String?,
            artPath: String?,
        ) {}
        override suspend fun updatePath(oldPath: String, newPath: String) {}
        override suspend fun deleteById(songId: Long) { rows.remove(songId); emit() }
        override suspend fun deleteByIds(ids: List<Long>) { ids.forEach(rows::remove); emit() }
        override suspend fun deleteByPath(path: String) {
            rows.entries.removeIf { it.value.path == path }; emit()
        }
        override suspend fun deleteByPaths(paths: List<String>) {
            val set = paths.toSet()
            rows.entries.removeIf { it.value.path in set }; emit()
        }
        override suspend fun deleteUnderFolder(prefix: String, exactPath: String) {}
        override suspend fun deleteLocalNotIn(validPaths: List<String>) {}
        override suspend fun clearAllLocal() { rows.entries.removeIf { it.value.isLocal }; emit() }
        override suspend fun clearAll() { rows.clear(); emit() }
    }

    private class FakeAlbumDao(private val songDao: FakeSongDao) : AlbumDao {
        private val rows = linkedMapOf<Long, AlbumEntity>()
        private val flow = MutableStateFlow<List<AlbumEntity>>(emptyList())
        private var nextId = 1L

        private fun emit() {
            flow.value = rows.values.sortedBy { it.name.lowercase() }
        }

        override fun observeAll(): Flow<List<AlbumEntity>> = flow
        override suspend fun getAll(): List<AlbumEntity> = rows.values.sortedBy { it.name.lowercase() }
        override suspend fun getById(id: Long): AlbumEntity? = rows[id]
        override suspend fun getByName(name: String): AlbumEntity? = rows.values.firstOrNull { it.name == name }

        override suspend fun insertIgnore(albums: List<AlbumEntity>) {
            for (album in albums) {
                if (rows.values.none { it.name == album.name }) {
                    val assignedId = if (album.id > 0L) album.id else nextId++
                    rows[assignedId] = album.copy(id = assignedId)
                }
            }
            emit()
        }

        override suspend fun upsert(album: AlbumEntity): Long {
            val existing = getByName(album.name)
            val assignedId = existing?.id ?: if (album.id > 0L) album.id else nextId++
            rows[assignedId] = album.copy(id = assignedId)
            emit()
            return assignedId
        }

        override suspend fun update(album: AlbumEntity) { rows[album.id] = album; emit() }
        override suspend fun updateAll(albums: List<AlbumEntity>) { albums.forEach { rows[it.id] = it }; emit() }
        override suspend fun updateArtPathIfEmpty(name: String, artPath: String) {}
        override suspend fun updateMetadata(albumId: Long, name: String, artist: String?, year: Int?, artPath: String?) {}
        override suspend fun deleteById(id: Long) { rows.remove(id); emit() }
        override suspend fun deleteByIds(ids: List<Long>) { ids.forEach(rows::remove); emit() }
        override suspend fun deleteOrphans() {
            val activeAlbums = songDao.getAllSongs().mapNotNull { it.album?.takeIf(String::isNotEmpty) }.toSet()
            rows.entries.removeIf { it.value.name !in activeAlbums }
            emit()
        }
        override suspend fun deleteAll() { rows.clear(); emit() }
    }

    private class FakeArtistDao : ArtistDao {
        private val rows = linkedMapOf<Long, ArtistEntity>()
        private val flow = MutableStateFlow<List<ArtistEntity>>(emptyList())
        private var nextId = 1L

        private fun emit() {
            flow.value = rows.values.sortedBy { it.name.lowercase() }
        }

        override fun observeAll(): Flow<List<ArtistEntity>> = flow
        override suspend fun getAll(): List<ArtistEntity> = rows.values.sortedBy { it.name.lowercase() }
        override suspend fun getById(id: Long): ArtistEntity? = rows[id]
        override suspend fun getByName(name: String): ArtistEntity? =
            rows.values.firstOrNull { it.name.equals(name, ignoreCase = true) }

        override suspend fun insertIgnore(artists: List<ArtistEntity>) {
            for (artist in artists) {
                if (rows.values.none { it.name.equals(artist.name, ignoreCase = true) }) {
                    val assignedId = if (artist.id > 0L) artist.id else nextId++
                    rows[assignedId] = artist.copy(id = assignedId)
                }
            }
            emit()
        }

        override suspend fun update(artist: ArtistEntity) { rows[artist.id] = artist; emit() }
        override suspend fun updateAll(artists: List<ArtistEntity>) { artists.forEach { rows[it.id] = it }; emit() }
        override suspend fun updateArtPathIfEmpty(name: String, artPath: String) {}
        override suspend fun updateArtistImage(artistId: Long, imageUrl: String?, locked: Boolean) {}
        override suspend fun updateArtistImageIfUnlocked(artistId: Long, imageUrl: String?) {}
        override suspend fun deleteById(id: Long) { rows.remove(id); emit() }
        override suspend fun deleteByIds(ids: List<Long>) { ids.forEach(rows::remove); emit() }
        override suspend fun deleteUnlocked() { rows.entries.removeIf { !it.value.artistImageLocked }; emit() }
        override suspend fun deleteAll() { rows.clear(); emit() }
    }
}
