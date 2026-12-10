package com.looper.music.data.scanner

import android.content.Context
import android.media.MediaMetadataRetriever
import android.media.MediaScannerConnection
import android.util.Log
import com.looper.music.core.preferences.AppJsonStore
import com.looper.music.data.db.AlbumDao
import com.looper.music.data.db.AlbumEntity
import com.looper.music.data.db.ArtistDao
import com.looper.music.data.db.SongDao
import com.looper.music.data.db.SongEntity
import com.looper.music.data.settings.SettingsRepository
import com.looper.music.playback.lyrics.Id3SyltReader
import com.looper.music.playback.lyrics.TimedLrcWriter
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

data class ScanProgress(
    val isScanning: Boolean = false,
    val scannedCount: Int = 0,
    val totalCount: Int = 0,
)

@Singleton
class LibraryScanner @Inject constructor(
    @ApplicationContext private val context: Context,
    private val songDao: SongDao,
    private val albumDao: AlbumDao,
    private val artistDao: ArtistDao,
    private val jsonStore: AppJsonStore,
    private val settingsRepository: SettingsRepository,
    private val mediaStoreSource: MediaStoreSource,
    private val safFolderService: SafFolderService,
    private val artistCatalog: ArtistCatalog,
    private val artworkDownloaderService: ArtworkDownloaderService,
    private val artistImageService: ArtistImageService,
) {
    private val scanMutex = Mutex()
    private val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var artistPortraitJob: Job? = null

    private val _progress = MutableStateFlow(ScanProgress())
    val progress: StateFlow<ScanProgress> = _progress.asStateFlow()

    private val artDir: File by lazy {
        File(context.filesDir, "album_art").apply { mkdirs() }
    }

    /**
     * Runs a full 3-source discovery merge (Filesystem walk + MediaStore + SAF persisted trees)
     * followed by Pass-1 quick insert and Pass-2 concurrent enrichment (`concurrency = 3`).
     *
     * [AlbumEntity] upserts and [ArtistCatalog.sync] strictly run AFTER each enriched batch
     * so album/artist artwork and metadata populate cleanly.
     */
    suspend fun scanDeviceLibrary(): Int = withContext(Dispatchers.IO) {
        if (!scanMutex.tryLock()) return@withContext 0
        _progress.value = ScanProgress(isScanning = true, scannedCount = 0, totalCount = 0)

        try {
            val cfg = settingsRepository.settings.first()
            val includeSystemAndMessagingAudio = cfg.includeSystemAndMessagingAudio
            val downloadArtworkIfMissing = cfg.enableInternet && cfg.downloadArtwork
            val excludedFolders = (StorageAccess.loadExcludedFolders(jsonStore) + cfg.excludedFolders)
                .filter { it.isNotBlank() }
                .distinct()

            val roots = if (StorageAccess.hasAllFilesAccess(context)) {
                StorageAccess.wholeStorageRoots()
            } else {
                (cfg.libraryFolders + safFolderService.getPersistedFolders() + StorageAccess.DEFAULT_SCAN_ROOTS)
                    .filter { it.isNotBlank() }
                    .distinct()
            }

            val mediaStoreItems = mediaStoreSource.query(
                includeSystemAndMessagingAudio = includeSystemAndMessagingAudio,
                minDurationMs = 0L,
                minSizeBytes = 0L,
            )
            val safPaths = safFolderService.listAudioFiles(StorageAccess.SUPPORTED_DOT_EXTENSIONS)

            val result = executeTwoPassScan(
                roots = roots,
                songDao = songDao,
                albumDao = albumDao,
                artistCatalog = artistCatalog,
                artDir = artDir,
                excludedFolders = excludedFolders,
                includeSystemAndMessagingAudio = includeSystemAndMessagingAudio,
                mediaStoreItems = mediaStoreItems,
                safPaths = safPaths,
                downloadArtworkIfMissing = downloadArtworkIfMissing,
                artworkDownloader = { album, artist, title ->
                    artworkDownloaderService.downloadArtwork(
                        album = album,
                        artist = artist,
                        title = title,
                    )
                },
                onProgress = { _progress.value = it },
            )

            if (downloadArtworkIfMissing) {
                artistPortraitJob?.cancel()
                artistPortraitJob = backgroundScope.launch {
                    artistImageService.enrichMissingArtists()
                }
            }

            _progress.value = ScanProgress(
                isScanning = false,
                scannedCount = result.songsCount,
                totalCount = result.songsCount,
            )
            result.songsCount
        } catch (e: Exception) {
            Log.e(TAG, "Library scan failed", e)
            _progress.value = ScanProgress()
            0
        } finally {
            scanMutex.unlock()
        }
    }

    /**
     * Scans a single directory [path] using the 2-pass discovery & enrichment pipeline
     * and returns a [ScanResult] with the discovered song count and parent folders.
     */
    suspend fun scanDirectory(path: String): ScanResult = withContext(Dispatchers.IO) {
        if (!scanMutex.tryLock()) return@withContext ScanResult(songsCount = 0)
        _progress.value = ScanProgress(isScanning = true, scannedCount = 0, totalCount = 0)

        try {
            val cfg = settingsRepository.settings.first()
            val includeSystemAndMessagingAudio = cfg.includeSystemAndMessagingAudio
            val downloadArtworkIfMissing = cfg.enableInternet && cfg.downloadArtwork
            val excludedFolders = (StorageAccess.loadExcludedFolders(jsonStore) + cfg.excludedFolders)
                .filter { it.isNotBlank() }
                .distinct()

            val result = executeTwoPassScan(
                roots = listOf(path),
                songDao = songDao,
                albumDao = albumDao,
                artistCatalog = artistCatalog,
                artDir = artDir,
                excludedFolders = excludedFolders,
                includeSystemAndMessagingAudio = includeSystemAndMessagingAudio,
                downloadArtworkIfMissing = downloadArtworkIfMissing,
                artworkDownloader = { album, artist, title ->
                    artworkDownloaderService.downloadArtwork(
                        album = album,
                        artist = artist,
                        title = title,
                    )
                },
                onProgress = { _progress.value = it },
            )

            _progress.value = ScanProgress(
                isScanning = false,
                scannedCount = result.songsCount,
                totalCount = result.songsCount,
            )
            result
        } catch (e: Exception) {
            Log.e(TAG, "Directory scan failed for $path", e)
            _progress.value = ScanProgress()
            ScanResult(songsCount = 0)
        } finally {
            scanMutex.unlock()
        }
    }

    /**
     * Invalidates discovery caches, triggers Android MediaScanner on primary storage,
     * and runs a full scan. Set [reEnrichAll] to re-read tags/artwork for all local tracks.
     */
    suspend fun rescanAll(reEnrichAll: Boolean = false): Int = withContext(Dispatchers.IO) {
        mediaStoreSource.invalidateCache()
        safFolderService.invalidateCache()
        runCatching {
            MediaScannerConnection.scanFile(
                context,
                arrayOf("/storage/emulated/0"),
                null,
            ) { _, _ -> }
        }
        if (reEnrichAll) {
            val locals = songDao.getLocalSongs()
            for (chunk in locals.chunked(BATCH_SIZE)) {
                songDao.updateAll(chunk.map { it.copy(needsEnrichment = true) })
            }
        }
        scanDeviceLibrary()
    }

    /**
     * Clears local songs, albums, and unlocked artists, invalidates caches,
     * and performs a fresh library scan (preserving remote `yt:`/`src:` entries
     * and locked custom artist portraits).
     */
    suspend fun resetLibrary(): Int = withContext(Dispatchers.IO) {
        artistPortraitJob?.cancel()
        mediaStoreSource.invalidateCache()
        safFolderService.invalidateCache()
        songDao.clearAllLocal()
        albumDao.deleteAll()
        artistDao.deleteUnlocked()
        scanDeviceLibrary()
    }

    /**
     * Removes local songs matching system/messaging audio rules when that
     * setting is turned off, then prunes orphaned albums and artists.
     */
    suspend fun cleanupFilteredAudio(includeSystemAndMessagingAudio: Boolean): Int =
        withContext(Dispatchers.IO) {
            val localSongs = songDao.getLocalSongs()
            val deleteIds = localSongs
                .filter { StorageAccess.isIgnoredScanPath(it.path, includeSystemAndMessagingAudio) }
                .map { it.id }
            if (deleteIds.isEmpty()) return@withContext 0
            for (chunk in deleteIds.chunked(500)) {
                songDao.deleteByIds(chunk)
            }
            albumDao.deleteOrphans()
            artistCatalog.sync()
            deleteIds.size
        }

    companion object {
        private const val TAG = "LibraryScanner"
        private const val BATCH_SIZE = 25
        private const val ENRICHMENT_CONCURRENCY = 3
        private const val UNKNOWN_ALBUM = "Unknown Album"
        private const val SOURCE_EMBEDDED_PREFIX = "[source:embedded]"
        private const val SOURCE_SIDECAR_PREFIX = "[source:sidecar]"
        private const val NOT_FOUND_TAG = "[source:not_found]"

        private val ID3V1_CODE_REGEX = Regex("""^\(?(\d{1,3})\)?$""")

        /**
         * Core 3-source merge + Pass-1 fast discovery + Pass-2 concurrent enrichment
         * pipeline. Kept pure-Kotlin (accepting DAOs and [artDir] directly) so both
         * [LibraryScanner] and JVM unit tests execute the exact same Pass-1/Pass-2 code.
         */
        internal suspend fun executeTwoPassScan(
            roots: List<String>,
            songDao: SongDao,
            albumDao: AlbumDao,
            artistCatalog: ArtistCatalog,
            artDir: File,
            excludedFolders: List<String> = emptyList(),
            includeSystemAndMessagingAudio: Boolean = false,
            mediaStoreItems: List<MediaStoreItem> = emptyList(),
            safPaths: List<String> = emptyList(),
            downloadArtworkIfMissing: Boolean = false,
            artworkDownloader: (suspend (album: String?, artist: String?, title: String) -> String?)? = null,
            onProgress: (ScanProgress) -> Unit = {},
            batchDelayMs: Long = 40L,
        ): ScanResult {
            // 1. Direct Filesystem Walk
            val discoveredByCanonical = linkedMapOf<String, String>()
            fun registerPath(path: String) {
                if (path.isBlank() || !StorageAccess.isSupportedExtension(path)) return
                if (StorageAccess.isIgnoredScanPath(path, includeSystemAndMessagingAudio)) return
                if (StorageAccess.isUnderExcludedFolder(path, excludedFolders)) return
                val canonical = canonicalPathOf(path)
                discoveredByCanonical.putIfAbsent(canonical, path)
            }

            for (root in roots) {
                val walked = StorageAccess.walkDirectory(
                    rootPath = root,
                    includeSystemAndMessagingAudio = includeSystemAndMessagingAudio,
                    minSizeBytes = 0L,
                    excludedFolders = excludedFolders,
                )
                for (path in walked) registerPath(path)
            }

            // 2. Android MediaStore Query (pre-fetched by caller)
            val mediaStoreMap = HashMap<String, MediaStoreItem>(mediaStoreItems.size * 2)
            for (item in mediaStoreItems) {
                mediaStoreMap[item.path] = item
                mediaStoreMap[canonicalPathOf(item.path)] = item
                registerPath(item.path)
            }

            // 3. Persisted SAF Trees (pre-fetched by caller)
            for (path in safPaths) {
                if (File(path).exists()) {
                    registerPath(path)
                }
            }

            val discoveredPaths = discoveredByCanonical.values.toList()
            val discoveredCanonicalSet = discoveredByCanonical.keys
            val musicFolders = discoveredPaths.mapNotNull { File(it).parent }.toSet()

            // Remove vanished local songs (preserving yt: / src: remote entries).
            val existingLocal = songDao.getLocalSongs()
            val existingByPath = HashMap<String, SongEntity>(existingLocal.size * 2)
            for (song in existingLocal) {
                existingByPath[song.path] = song
                existingByPath[canonicalPathOf(song.path)] = song
            }

            if (discoveredPaths.isNotEmpty()) {
                val vanishedIds = existingLocal
                    .filter { song ->
                        val canonical = canonicalPathOf(song.path)
                        canonical !in discoveredCanonicalSet && !File(song.path).exists()
                    }
                    .map { it.id }
                for (chunk in vanishedIds.chunked(500)) {
                    songDao.deleteByIds(chunk)
                }
            } else if (existingLocal.isNotEmpty()) {
                val missingIds = existingLocal
                    .filter { !File(it.path).exists() }
                    .map { it.id }
                for (chunk in missingIds.chunked(500)) {
                    songDao.deleteByIds(chunk)
                }
            }

            // Pass 1: Fast Discovery in batches of 25
            val pass1Queue = discoveredPaths.mapNotNull { path ->
                val canonical = canonicalPathOf(path)
                val existing = existingByPath[path] ?: existingByPath[canonical]
                if (existing == null || existing.needsEnrichment) {
                    buildQuickSong(
                        path = existing?.path ?: path,
                        existing = existing,
                        mediaItem = mediaStoreMap[path] ?: mediaStoreMap[canonical],
                    )
                } else {
                    null
                }
            }

            for (batch in pass1Queue.chunked(BATCH_SIZE)) {
                songDao.upsertPreservingIds(batch)
            }

            // Backfill missing genres / durations on previously-enriched songs
            backfillMissingGenresAndDurations(songDao, mediaStoreMap)

            // Pass 2: Concurrent Enrichment (concurrency = 3)
            val pending = songDao.getPendingEnrichment()
            val totalWork = maxOf(discoveredPaths.size, pending.size)
            onProgress(
                ScanProgress(
                    isScanning = true,
                    scannedCount = (totalWork - pending.size).coerceAtLeast(0),
                    totalCount = totalWork,
                ),
            )

            val folderArtCache = ConcurrentHashMap<String, String?>()
            val semaphore = Semaphore(ENRICHMENT_CONCURRENCY)
            var processedPending = 0

            for (batch in pending.chunked(BATCH_SIZE)) {
                val results = coroutineScope {
                    batch.map { song ->
                        async {
                            semaphore.withPermit {
                                enrichSong(
                                    song = song,
                                    mediaItem = mediaStoreMap[song.path]
                                        ?: mediaStoreMap[canonicalPathOf(song.path)],
                                    folderArtCache = folderArtCache,
                                    artDir = artDir,
                                    downloadArtworkIfMissing = downloadArtworkIfMissing,
                                    artworkDownloader = artworkDownloader,
                                )
                            }
                        }
                    }.awaitAll()
                }

                val updatedSongs = mutableListOf<SongEntity>()
                val goneIds = mutableListOf<Long>()
                batch.forEachIndexed { idx, original ->
                    val enriched = results[idx]
                    if (enriched == null) {
                        goneIds += original.id
                    } else {
                        updatedSongs += enriched
                    }
                }

                if (updatedSongs.isNotEmpty()) {
                    songDao.updateAll(updatedSongs)
                    // CRITICAL: Upsert albums and sync artists AFTER enrichment updates the batch!
                    upsertAlbumsFromSongs(updatedSongs, albumDao)
                    artistCatalog.sync()
                }
                if (goneIds.isNotEmpty()) {
                    songDao.deleteByIds(goneIds)
                }

                processedPending += batch.size
                val doneCount = (totalWork - pending.size + processedPending).coerceAtMost(totalWork)
                onProgress(
                    ScanProgress(
                        isScanning = true,
                        scannedCount = doneCount,
                        totalCount = totalWork,
                    ),
                )
                if (batchDelayMs > 0L) {
                    delay(batchDelayMs)
                }
            }

            // Final consistency sync (handles deletions or albums/artists when pending was empty)
            albumDao.deleteOrphans()
            val allSongs = songDao.getAllSongs()
            if (allSongs.isNotEmpty()) {
                upsertAlbumsFromSongs(allSongs, albumDao)
            }
            artistCatalog.sync()

            return ScanResult(songsCount = discoveredPaths.size, musicFolders = musicFolders)
        }

        private fun buildQuickSong(
            path: String,
            existing: SongEntity?,
            mediaItem: MediaStoreItem?,
        ): SongEntity {
            val file = File(path)
            val filename = file.nameWithoutExtension
            var title = mediaItem?.title?.trim()?.takeIf { it.isNotEmpty() }
            var artist = mediaItem?.artist?.trim()?.takeIf {
                it.isNotEmpty() && !it.equals("<unknown>", ignoreCase = true)
            }
            val album = mediaItem?.album?.trim()?.takeIf {
                it.isNotEmpty() && !it.equals("<unknown>", ignoreCase = true)
            }

            if (ArtistNames.isUnknown(artist) && filename.contains(" - ")) {
                val parts = filename.split(" - ")
                if (parts.size >= 2) {
                    artist = parts[0].trim().takeIf { it.isNotEmpty() }
                    if (title.isNullOrBlank() || title == filename) {
                        title = parts.drop(1).joinToString(" - ").trim().takeIf { it.isNotEmpty() }
                    }
                }
            }

            val cleanTitle = title ?: existing?.title?.takeIf { it.isNotBlank() } ?: filename
            val cleanArtist = artist ?: existing?.artist ?: ArtistNames.UNKNOWN
            val cleanAlbum = album ?: existing?.album ?: UNKNOWN_ALBUM
            val cleanGenre = cleanGenre(mediaItem?.genre) ?: existing?.genre
            val durationMs = mediaItem?.durationMs?.takeIf { it > 0L } ?: existing?.durationMs
            val dateAdded = existing?.dateAdded
                ?: mediaItem?.dateAddedMs?.takeIf { it > 0L }
                ?: runCatching { file.lastModified() }.getOrDefault(0L).takeIf { it > 0L }
                ?: System.currentTimeMillis()

            return SongEntity(
                id = existing?.id ?: 0L,
                path = path,
                title = cleanTitle,
                artist = cleanArtist,
                album = cleanAlbum,
                genre = cleanGenre,
                durationMs = durationMs,
                trackNumber = mediaItem?.trackNumber ?: existing?.trackNumber,
                year = mediaItem?.year ?: existing?.year,
                artPath = existing?.artPath,
                dateAdded = dateAdded,
                playCount = existing?.playCount ?: 0,
                lastPlayed = existing?.lastPlayed,
                totalListenedMs = existing?.totalListenedMs ?: 0L,
                lastPositionMs = existing?.lastPositionMs ?: 0L,
                isFavorite = existing?.isFavorite ?: false,
                lyrics = existing?.lyrics,
                hasCustomEqualizer = existing?.hasCustomEqualizer ?: false,
                equalizerGains = existing?.equalizerGains,
                lyricsOffsetMs = existing?.lyricsOffsetMs,
                needsEnrichment = true,
                bitrateKbps = existing?.bitrateKbps,
                sampleRateHz = existing?.sampleRateHz,
                codec = existing?.codec ?: file.extension.uppercase().takeIf { it.isNotEmpty() },
            )
        }

        private suspend fun backfillMissingGenresAndDurations(
            songDao: SongDao,
            mediaStoreMap: Map<String, MediaStoreItem>,
        ) {
            val genreless = songDao.getMissingGenre()
            val genreUpdates = mutableListOf<SongEntity>()
            for (song in genreless) {
                val item = mediaStoreMap[song.path] ?: mediaStoreMap[canonicalPathOf(song.path)]
                val genre = cleanGenre(item?.genre)
                if (genre != null) {
                    genreUpdates += song.copy(genre = genre)
                }
            }
            if (genreUpdates.isNotEmpty()) {
                for (chunk in genreUpdates.chunked(BATCH_SIZE)) {
                    songDao.updateAll(chunk)
                }
            }

            val durationless = songDao.getMissingDuration()
            if (durationless.isEmpty()) return
            val durationUpdates = mutableListOf<SongEntity>()
            for (song in durationless) {
                val item = mediaStoreMap[song.path] ?: mediaStoreMap[canonicalPathOf(song.path)]
                var duration = item?.durationMs?.takeIf { it > 0L }
                if (duration == null && song.isLocal && File(song.path).exists()) {
                    duration = readDurationFallback(song.path)
                }
                if (duration != null && duration > 0L) {
                    durationUpdates += song.copy(durationMs = duration)
                }
            }
            if (durationUpdates.isNotEmpty()) {
                for (chunk in durationUpdates.chunked(BATCH_SIZE)) {
                    songDao.updateAll(chunk)
                }
            }
        }

        private suspend fun enrichSong(
            song: SongEntity,
            mediaItem: MediaStoreItem?,
            folderArtCache: ConcurrentHashMap<String, String?>,
            artDir: File,
            downloadArtworkIfMissing: Boolean,
            artworkDownloader: (suspend (album: String?, artist: String?, title: String) -> String?)?,
        ): SongEntity? {
            val file = File(song.path)
            if (!file.exists()) return null

            var title: String? = null
            var artist: String? = null
            var album: String? = null
            var genre: String? = null
            var durationMs: Long? = null
            var trackNumber: Int? = null
            var year: Int? = null
            var pictureData: ByteArray? = null
            var embeddedLyrics: String? = null
            var bitrateKbps: Int? = song.bitrateKbps
            var sampleRateHz: Int? = song.sampleRateHz
            var codec: String? = song.codec ?: file.extension.uppercase().takeIf { it.isNotEmpty() }

            // 1. Tag & header read via jaudiotagger
            runCatching {
                val audioFile = AudioFileIO.read(file)
                val header = audioFile.audioHeader
                if (header != null) {
                    bitrateKbps = header.bitRateAsNumber.toInt().takeIf { it > 0 } ?: bitrateKbps
                    sampleRateHz = header.sampleRateAsNumber.takeIf { it > 0 } ?: sampleRateHz
                    codec = header.encodingType?.takeIf { it.isNotBlank() }?.uppercase() ?: codec
                    val trackLenSec = header.trackLength
                    if (trackLenSec > 0) {
                        durationMs = trackLenSec * 1000L
                    }
                }
                val tag = audioFile.tag
                if (tag != null) {
                    title = tag.getFirst(FieldKey.TITLE)?.takeIf { it.isNotBlank() }
                    artist = tag.getFirst(FieldKey.ARTIST)?.takeIf { it.isNotBlank() }
                    album = tag.getFirst(FieldKey.ALBUM)?.takeIf { it.isNotBlank() }
                    genre = cleanGenre(tag.getFirst(FieldKey.GENRE))
                    trackNumber = tag.getFirst(FieldKey.TRACK)
                        ?.substringBefore('/')
                        ?.trim()
                        ?.toIntOrNull()
                        ?.takeIf { it > 0 }
                    year = tag.getFirst(FieldKey.YEAR)
                        ?.trim()
                        ?.take(4)
                        ?.toIntOrNull()
                        ?.takeIf { it in 1000..9999 }
                    pictureData = tag.firstArtwork?.binaryData?.takeIf { it.isNotEmpty() }
                    embeddedLyrics = tag.getFirst(FieldKey.LYRICS)?.takeIf { it.isNotBlank() }
                }
            }

            // Check ID3v2 SYLT / SLT synced lyrics for MP3 / ID3-tagged files
            if (file.extension.equals("mp3", ignoreCase = true) || embeddedLyrics == null) {
                val syltLines = Id3SyltReader.readFromFile(file)
                if (syltLines.isNotEmpty()) {
                    val lrc = TimedLrcWriter.write(syltLines)
                    if (lrc.isNotBlank()) {
                        embeddedLyrics = lrc
                    }
                }
            }

            // 2. MediaMetadataRetriever fallback for fields jaudiotagger couldn't parse
            if (title == null || artist == null || album == null || genre == null ||
                durationMs == null || durationMs <= 0L || pictureData == null || bitrateKbps == null
            ) {
                var mmr: MediaMetadataRetriever? = null
                try {
                    mmr = MediaMetadataRetriever()
                    mmr.setDataSource(song.path)
                    if (title.isNullOrBlank()) {
                        title = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                            ?.takeIf { it.isNotBlank() }
                    }
                    if (artist.isNullOrBlank()) {
                        artist = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                            ?.takeIf { it.isNotBlank() }
                    }
                    if (album.isNullOrBlank()) {
                        album = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                            ?.takeIf { it.isNotBlank() }
                    }
                    if (genre.isNullOrBlank()) {
                        genre = cleanGenre(mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE))
                    }
                    if (durationMs == null || durationMs <= 0L) {
                        durationMs = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                            ?.toLongOrNull()
                            ?.takeIf { it > 0L }
                    }
                    if (trackNumber == null) {
                        trackNumber = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER)
                            ?.substringBefore('/')
                            ?.trim()
                            ?.toIntOrNull()
                            ?.takeIf { it > 0 }
                    }
                    if (year == null) {
                        year = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_YEAR)
                            ?.trim()
                            ?.take(4)
                            ?.toIntOrNull()
                            ?.takeIf { it in 1000..9999 }
                    }
                    if (bitrateKbps == null) {
                        val bps = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toLongOrNull()
                        if (bps != null && bps > 0L) {
                            bitrateKbps = (bps / 1000L).toInt().takeIf { it > 0 }
                        }
                    }
                    if (pictureData == null) {
                        pictureData = mmr.embeddedPicture?.takeIf { it.isNotEmpty() }
                    }
                } catch (_: Throwable) {
                    // Unsupported or unreadable file for MMR (or JVM test stub); ignore.
                } finally {
                    runCatching { mmr?.release() }
                }
            }

            // 3. MediaStore fallback
            if (mediaItem != null) {
                if (title.isNullOrBlank()) title = mediaItem.title?.takeIf { it.isNotBlank() }
                if (artist.isNullOrBlank()) artist = mediaItem.artist?.takeIf { it.isNotBlank() }
                if (album.isNullOrBlank()) album = mediaItem.album?.takeIf { it.isNotBlank() }
                if (durationMs == null || durationMs <= 0L) {
                    durationMs = mediaItem.durationMs.takeIf { it > 0L }
                }
                if (trackNumber == null) trackNumber = mediaItem.trackNumber
                if (year == null) year = mediaItem.year
                if (genre == null) genre = cleanGenre(mediaItem.genre)
            }

            // Preserve any non-empty genre/duration from existing DB row
            genre = genre ?: song.genre
            if ((durationMs == null || durationMs <= 0L) && (song.durationMs ?: 0L) > 0L) {
                durationMs = song.durationMs
            }

            // 4. Filename fallback ("Artist - Title")
            val filename = file.nameWithoutExtension
            if (ArtistNames.isUnknown(artist) && filename.contains(" - ")) {
                val parts = filename.split(" - ")
                if (parts.size >= 2) {
                    artist = parts[0].trim().takeIf { it.isNotEmpty() }
                    if (title.isNullOrBlank() || title == filename) {
                        title = parts.drop(1).joinToString(" - ").trim().takeIf { it.isNotEmpty() }
                    }
                }
            }

            val cleanTitle = title?.trim()?.takeIf { it.isNotEmpty() } ?: filename
            val cleanArtist = artist?.trim()?.takeIf {
                it.isNotEmpty() && !it.equals("<unknown>", ignoreCase = true)
            } ?: ArtistNames.UNKNOWN
            val cleanAlbum = album?.trim()?.takeIf {
                it.isNotEmpty() && !it.equals("<unknown>", ignoreCase = true)
            } ?: UNKNOWN_ALBUM

            // 5. Artwork resolution cascade:
            //    existing valid path -> embedded picture -> folder artwork -> iTunes Search API
            var artPath = song.artPath?.takeIf { it.isNotBlank() && File(it).exists() }
            if (artPath == null && pictureData != null && pictureData.isNotEmpty()) {
                artPath = saveEmbeddedArtwork(artDir, cleanAlbum, pictureData)
            }
            if (artPath == null) {
                artPath = ArtworkLookup.findFolderArtwork(song.path, folderArtCache)
            }
            if (artPath == null && downloadArtworkIfMissing && artworkDownloader != null) {
                artPath = artworkDownloader(cleanAlbum, cleanArtist, cleanTitle)
            }

            // 6. Lyrics resolution cascade: embedded (SYLT/USLT) -> sidecar .lrc
            val sidecarLrc = readSidecarLrc(song.path)
            val scannedLyrics = when {
                !embeddedLyrics.isNullOrBlank() -> "$SOURCE_EMBEDDED_PREFIX\n$embeddedLyrics"
                !sidecarLrc.isNullOrBlank() -> "$SOURCE_SIDECAR_PREFIX\n$sidecarLrc"
                else -> null
            }
            val mergedLyrics = mergeScannedLyrics(existing = song.lyrics, scanned = scannedLyrics)

            val fileDate = song.dateAdded.takeIf { it > 0L }
                ?: runCatching { file.lastModified() }.getOrDefault(0L).takeIf { it > 0L }
                ?: System.currentTimeMillis()

            return song.copy(
                title = cleanTitle,
                artist = cleanArtist,
                album = cleanAlbum,
                genre = genre,
                durationMs = durationMs,
                trackNumber = trackNumber,
                year = year,
                artPath = artPath,
                dateAdded = fileDate,
                lyrics = mergedLyrics,
                needsEnrichment = false,
                bitrateKbps = bitrateKbps,
                sampleRateHz = sampleRateHz,
                codec = codec,
            )
        }

        private suspend fun upsertAlbumsFromSongs(songs: List<SongEntity>, albumDao: AlbumDao) {
            val albums = songs
                .filter { !it.album.isNullOrBlank() }
                .groupBy { it.album!! }
                .map { (albumName, group) ->
                    val validArt = group
                        .mapNotNull { s -> s.artPath?.takeIf { it.isNotBlank() && File(it).exists() } }
                        .firstOrNull()
                    val primaryArtist = group
                        .mapNotNull { s -> s.artist?.takeIf { !ArtistNames.isUnknown(it) } }
                        .firstOrNull()
                        ?: group.firstOrNull()?.artist
                    val year = group.mapNotNull { it.year?.takeIf { y -> y > 0 } }.firstOrNull()
                    val earliestDate = group.minOf { it.dateAdded }

                    AlbumEntity(
                        name = albumName,
                        artist = primaryArtist,
                        artPath = validArt,
                        year = year,
                        dateAdded = earliestDate,
                    )
                }
            if (albums.isNotEmpty()) {
                albumDao.upsertAllByName(albums)
            }
        }

        private fun readDurationFallback(path: String): Long? {
            runCatching {
                val lenSec = AudioFileIO.read(File(path)).audioHeader?.trackLength ?: 0
                if (lenSec > 0) return lenSec * 1000L
            }
            var mmr: MediaMetadataRetriever? = null
            return try {
                mmr = MediaMetadataRetriever()
                mmr.setDataSource(path)
                mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
            } catch (_: Throwable) {
                null
            } finally {
                runCatching { mmr?.release() }
            }
        }

        private fun saveEmbeddedArtwork(artDir: File, albumName: String, bytes: ByteArray): String? {
            return runCatching {
                artDir.mkdirs()
                val safeAlbum = albumName
                    .replace(Regex("""[^\w\s]+"""), "")
                    .trim()
                    .replace(Regex("""\s+"""), "_")
                    .take(40)
                    .ifEmpty { "album" }
                val sig = "${bytes.size}_${bytes.take(12).joinToString(",")}_${bytes.takeLast(12).joinToString(",")}"
                val hash = sha1Short(sig)
                val target = File(artDir, "${safeAlbum}_$hash.jpg")
                if (!target.exists() || target.length() == 0L) {
                    target.writeBytes(bytes)
                }
                target.absolutePath
            }.getOrNull()
        }

        private fun readSidecarLrc(audioPath: String): String? {
            val file = File(audioPath)
            val lrcFile = File(file.parentFile, "${file.nameWithoutExtension}.lrc")
            return if (lrcFile.exists() && lrcFile.canRead()) {
                runCatching { lrcFile.readText(Charsets.UTF_8).trim() }
                    .getOrNull()
                    ?.takeIf { it.isNotEmpty() }
            } else {
                null
            }
        }

        private fun mergeScannedLyrics(existing: String?, scanned: String?): String? {
            if (existing.isNullOrBlank() || existing == NOT_FOUND_TAG) {
                return scanned ?: existing
            }
            if (scanned == null) return existing
            val isEmbeddedOrSidecar = existing.startsWith(SOURCE_EMBEDDED_PREFIX) ||
                existing.startsWith(SOURCE_SIDECAR_PREFIX)
            if (!isEmbeddedOrSidecar) return existing
            val existingBody = existing.substringAfter('\n', existing)
            val scannedBody = scanned.substringAfter('\n', scanned)
            return if (existingBody == scannedBody) existing else scanned
        }

        private fun canonicalPathOf(path: String): String =
            runCatching { File(path).canonicalPath }.getOrDefault(path)

        private fun sha1Short(input: String): String =
            MessageDigest.getInstance("SHA-1")
                .digest(input.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
                .take(12)

        /**
         * 148-entry ID3v1 genre table (0..147, standard + Winamp extensions).
         */
        val ID3V1_GENRES: List<String> = listOf(
            "Blues", "Classic Rock", "Country", "Dance", "Disco", "Funk", "Grunge", "Hip-Hop",
            "Jazz", "Metal", "New Age", "Oldies", "Other", "Pop", "R&B", "Rap",
            "Reggae", "Rock", "Techno", "Industrial", "Alternative", "Ska", "Death Metal", "Pranks",
            "Soundtrack", "Euro-Techno", "Ambient", "Trip-Hop", "Vocal", "Jazz+Funk", "Fusion", "Trance",
            "Classical", "Instrumental", "Acid", "House", "Game", "Sound Clip", "Gospel", "Noise",
            "Alternative Rock", "Bass", "Soul", "Punk", "Space", "Meditative", "Instrumental Pop", "Instrumental Rock",
            "Ethnic", "Gothic", "Darkwave", "Techno-Industrial", "Electronic", "Pop-Folk", "Eurodance", "Dream",
            "Southern Rock", "Comedy", "Cult", "Gangsta", "Top 40", "Christian Rap", "Pop/Funk", "Jungle",
            "Native American", "Cabaret", "New Wave", "Psychedelic", "Rave", "Showtunes", "Trailer", "Lo-Fi",
            "Tribal", "Acid Punk", "Acid Jazz", "Polka", "Retro", "Musical", "Rock & Roll", "Hard Rock",
            "Folk", "Folk-Rock", "National Folk", "Swing", "Fast Fusion", "Bebop", "Latin", "Revival",
            "Celtic", "Bluegrass", "Avantgarde", "Gothic Rock", "Progressive Rock", "Psychedelic Rock", "Symphonic Rock", "Slow Rock",
            "Big Band", "Chorus", "Easy Listening", "Acoustic", "Humour", "Speech", "Chanson", "Opera",
            "Chamber Music", "Sonata", "Symphony", "Booty Bass", "Primus", "Porn Groove", "Satire", "Slow Jam",
            "Club", "Tango", "Samba", "Folklore", "Ballad", "Power Ballad", "Rhythmic Soul", "Freestyle",
            "Duet", "Punk Rock", "Drum Solo", "A Cappella", "Euro-House", "Dance Hall", "Goa", "Drum & Bass",
            "Club-House", "Hardcore Techno", "Terror", "Indie", "BritPop", "Afro-Punk", "Polsk Punk", "Beat",
            "Christian Gangsta Rap", "Heavy Metal", "Black Metal", "Crossover", "Contemporary Christian", "Christian Rock", "Merengue", "Salsa",
            "Thrash Metal", "Anime", "J-Pop", "Synthpop",
        )

        fun cleanGenre(raw: String?): String? {
            var genre = raw?.trim()
            if (genre.isNullOrEmpty()) return null
            val match = ID3V1_CODE_REGEX.matchEntire(genre)
            if (match != null) {
                val index = match.groupValues[1].toIntOrNull() ?: return null
                if (index !in ID3V1_GENRES.indices) return null
                genre = ID3V1_GENRES[index]
            }
            val lower = genre.lowercase()
            if (lower == "unknown" || lower == "<unknown>") return null
            return genre
        }
    }
}
