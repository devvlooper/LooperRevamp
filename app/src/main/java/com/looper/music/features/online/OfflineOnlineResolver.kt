package com.looper.music.features.online

import com.looper.music.core.preferences.AppJsonStore
import com.looper.music.data.db.SongDao
import com.looper.music.data.db.SongEntity
import com.looper.music.data.scanner.ArtistNames
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

data class CleanEntity(
    val title: String,
    val primaryArtist: String,
)

@Serializable
data class TasteSeed(
    val title: String,
    val artist: String,
    val score: Double,
    val videoId: String? = null,
    val artistBrowseId: String? = null,
    val radioPlaylistId: String? = videoId?.let { "RDAMVM$it" },
)

@Serializable
data class ResolverCacheEntry(
    val videoId: String = "",
    val artistBrowseId: String? = null,
    val radioPlaylistId: String = if (videoId.isNotEmpty()) "RDAMVM$videoId" else "",
    val resolvedAtMs: Long = 0L,
) {
    val isNegative: Boolean
        get() = videoId.isEmpty() && artistBrowseId.isNullOrEmpty()

    fun isExpired(nowMs: Long = System.currentTimeMillis()): Boolean {
        val ageMs = nowMs - resolvedAtMs
        val ttl = if (isNegative) NEGATIVE_TTL_MS else POSITIVE_TTL_MS
        return ageMs > ttl
    }

    companion object {
        private const val POSITIVE_TTL_MS = 30L * 24 * 3_600_000L
        private const val NEGATIVE_TTL_MS = 7L * 24 * 3_600_000L
    }
}

/**
 * Bidirectional matcher between local library tracks and YouTube Music (`yt:`) entities.
 * - `resolveSong` / `resolveArtistBrowseId` / `resolveSeeds`: local -> `yt:` with persistent
 *   `guest_resolver_cache_v2` (max 500 entries, 30d hit / 7d miss TTL, ATV > OMV, Jaccard >= 0.6, <= 10s delta).
 * - `localTwin`: `yt:` / `src:` -> matching local library [SongEntity] (<= 3s delta).
 */
@Singleton
class OfflineOnlineResolver @Inject constructor(
    private val onlineApi: OnlineApi,
    private val jsonStore: AppJsonStore,
    private val songDao: SongDao,
) {
    private val memoryCache = ConcurrentHashMap<String, ResolverCacheEntry>()
    private val cacheMutex = Mutex()
    @Volatile
    private var loaded = false

    suspend fun initCache() {
        if (loaded) return
        cacheMutex.withLock {
            if (loaded) return
            val raw = jsonStore.getJson<Map<String, ResolverCacheEntry>>(CACHE_STORE_KEY)
            if (raw != null) {
                val now = System.currentTimeMillis()
                val valid = raw.entries
                    .filter { !it.value.isExpired(now) }
                    .sortedByDescending { it.value.resolvedAtMs }
                    .take(MAX_CACHE_ENTRIES)
                memoryCache.clear()
                for ((k, v) in valid) memoryCache[k] = v
            }
            loaded = true
        }
    }

    suspend fun clearNegativeCache() {
        initCache()
        memoryCache.entries.removeIf { it.value.isNegative }
        persistCache()
    }

    private suspend fun persistCache() {
        val now = System.currentTimeMillis()
        val snapshot = memoryCache.entries
            .filter { !it.value.isExpired(now) }
            .sortedByDescending { it.value.resolvedAtMs }
            .take(MAX_CACHE_ENTRIES)
            .associate { it.key to it.value }
        jsonStore.putJson(CACHE_STORE_KEY, snapshot)
    }

    /**
     * Resolves an offline song to a YouTube Music [TasteSeed] with match verification
     * and negative caching.
     */
    suspend fun resolveSong(
        rawTitle: String,
        rawArtist: String?,
        durationMs: Long? = null,
        score: Double = 1.0,
    ): TasteSeed? {
        initCache()
        val clean = cleanEntity(rawTitle, rawArtist)
        if (clean.title.isEmpty()) return null

        val key = "song|${cacheKey(clean.title, clean.primaryArtist)}"
        val cached = memoryCache[key]
        if (cached != null && !cached.isExpired()) {
            if (cached.isNegative) return null
            return TasteSeed(
                title = clean.title,
                artist = clean.primaryArtist,
                score = score,
                videoId = cached.videoId,
                artistBrowseId = cached.artistBrowseId,
                radioPlaylistId = cached.radioPlaylistId,
            )
        }

        return runCatching {
            val query = "${clean.title} ${clean.primaryArtist}".trim()
            val (songs, _) = onlineApi.searchSongs(query, automatic = true)
            val match = if (songs.isNotEmpty()) {
                pickBestMatch(
                    candidates = songs,
                    localTitle = clean.title,
                    localArtist = clean.primaryArtist,
                    localDurationMs = durationMs?.toInt(),
                )
            } else null

            if (match == null) {
                recordNegative(key)
                return@runCatching null
            }

            val entry = ResolverCacheEntry(
                videoId = match.videoId,
                artistBrowseId = null,
                radioPlaylistId = "RDAMVM${match.videoId}",
                resolvedAtMs = System.currentTimeMillis(),
            )
            memoryCache[key] = entry
            persistCache()
            TasteSeed(
                title = clean.title,
                artist = clean.primaryArtist,
                score = score,
                videoId = match.videoId,
                radioPlaylistId = entry.radioPlaylistId,
            )
        }.getOrNull()
    }

    suspend fun resolveArtistBrowseId(rawArtist: String): String? {
        initCache()
        val clean = cleanArtist(rawArtist)
        if (clean.isEmpty()) return null

        val key = "artist|${clean.lowercase()}"
        val cached = memoryCache[key]
        if (cached != null && !cached.isExpired()) {
            return if (cached.isNegative) null else cached.artistBrowseId
        }

        return runCatching {
            val collections = onlineApi.searchCollections(clean, CollectionKind.ARTIST, automatic = true)
            val normClean = normalizeForMatch(clean)
            val match = collections.firstOrNull {
                it.kind == CollectionKind.ARTIST && normalizeForMatch(it.title) == normClean
            }
            if (match != null && match.browseId.isNotEmpty()) {
                memoryCache[key] = ResolverCacheEntry(
                    videoId = "",
                    artistBrowseId = match.browseId,
                    radioPlaylistId = "",
                    resolvedAtMs = System.currentTimeMillis(),
                )
                persistCache()
                return@runCatching match.browseId
            }
            recordNegative(key)
            null
        }.getOrNull()
    }

    /** Resolves up to 5 [TasteSeed]s concurrently with a pool of [maxConcurrent] workers. */
    suspend fun resolveSeeds(
        seeds: List<TasteSeed>,
        maxConcurrent: Int = 3,
    ): List<TasteSeed> = coroutineScope {
        val capped = seeds.take(5)
        val sem = Semaphore(maxConcurrent.coerceAtLeast(1))
        capped.map { seed ->
            async {
                if (seed.videoId != null) seed
                else sem.withPermit {
                    resolveSong(seed.title, seed.artist, score = seed.score)
                }
            }
        }.awaitAll().filterNotNull()
    }

    private suspend fun recordNegative(key: String) {
        memoryCache[key] = ResolverCacheEntry(
            videoId = "",
            artistBrowseId = null,
            radioPlaylistId = "",
            resolvedAtMs = System.currentTimeMillis(),
        )
        persistCache()
    }

    /**
     * Finds the matching local library file for a remote (`yt:` / `src:`) [song].
     * Same normalized title, shared credited artist, and duration within 3 seconds.
     */
    suspend fun localTwin(song: SongEntity): SongEntity? = withContext(Dispatchers.IO) {
        val title = normalizeTitle(song.title)
        if (title.isEmpty()) return@withContext null
        val localSongs = songDao.getLocalSongs()
        if (localSongs.isEmpty()) return@withContext null

        val artistNames = ArtistNames.fromTags(localSongs.map { it.artist })
        val onlineArtists = artistNames.namesFor(song.artist, song.title)
            .map { it.lowercase() }
            .toSet()

        for (candidate in localSongs) {
            if (normalizeTitle(candidate.title) != title) continue
            val candArtists = artistNames.namesFor(candidate.artist, candidate.title)
            if (onlineArtists.isNotEmpty() && candArtists.none { it.lowercase() in onlineArtists }) {
                continue
            }
            val a = candidate.durationMs
            val b = song.durationMs
            if (a != null && a > 0L && b != null && b > 0L && abs(a - b) > 3_000L) {
                continue
            }
            return@withContext candidate
        }
        null
    }

    companion object {
        private const val CACHE_STORE_KEY = "guest_resolver_cache_v2"
        private const val MAX_CACHE_ENTRIES = 500

        private val TAG_BRACKET_PATTERN = Regex(
            """\s*[\(\[\{][^\)\]\}]*\b(official|music\s+video|video|audio|lyrics?|visuali[sz]er|remaster(ed)?(\s+\d{4})?|explicit|clean|hd|hq|4k|mv|\d{3}\s?kbps|flac|mp3)\b[^\)\]\}]*[\)\]\}]""",
            RegexOption.IGNORE_CASE,
        )
        private val TRACK_NUMBER_PATTERN = Regex("""^\d{1,3}(?:\s*[-.]\s+|\s+-\s+)""")
        private val FILE_EXTENSION_PATTERN = Regex(
            """\.(mp3|flac|m4a|wav|opus|ogg|aac|alac|wma)$""",
            RegexOption.IGNORE_CASE,
        )
        private val MULTI_ARTIST_DELIMITER = Regex(
            """\s+(?:feat\.?|ft\.?|featuring|x|vs\.?)\s+|\s*[,;&]\s*|\s+/\s+""",
            RegexOption.IGNORE_CASE,
        )
        private val DECORATION_REGEX = Regex(
            """[\(\[][^\)\]]*\b(official|lyrics?|audio|video|visuali[sz]er|remaster(ed)?|feat\.?|ft\.?|with)\b[^\)\]]*[\)\]]""",
            RegexOption.IGNORE_CASE,
        )
        private val TRAILING_FEAT_REGEX = Regex("""\s+(feat\.?|ft\.?|featuring)\s.*$""", RegexOption.IGNORE_CASE)
        private val NON_WORD_UNICODE = Regex("""[^\p{L}\p{N}]+""")

        fun normalizeTitle(t: String): String = t
            .replace(DECORATION_REGEX, " ")
            .replace(TRAILING_FEAT_REGEX, "")
            .lowercase()
            .replace(NON_WORD_UNICODE, " ")
            .trim()

        fun cleanTitle(rawTitle: String): String {
            var title = rawTitle.trim()
            title = title.replace(FILE_EXTENSION_PATTERN, "")
            title = title.replace(TRACK_NUMBER_PATTERN, "")
            title = title.replace(TAG_BRACKET_PATTERN, "")
            title = title.replace(Regex("""\s+"""), " ").trim()
            return title.ifEmpty { rawTitle.trim() }
        }

        fun cleanArtist(rawArtist: String?): String {
            if (rawArtist == null) return ""
            var artist = rawArtist.trim()
            if (artist.isEmpty()) return ""
            artist = artist.replace(FILE_EXTENSION_PATTERN, "")
            artist = artist.replace(TRACK_NUMBER_PATTERN, "")
            artist = artist.replace(TAG_BRACKET_PATTERN, "")
            val parts = artist.split(MULTI_ARTIST_DELIMITER)
            val primary = parts.firstOrNull()?.replace(Regex("""\s+"""), " ")?.trim().orEmpty()
            return primary.ifEmpty { artist }
        }

        fun cleanEntity(rawTitle: String, rawArtist: String?): CleanEntity {
            var title = cleanTitle(rawTitle)
            var artist = cleanArtist(rawArtist)
            if (artist.isEmpty() && title.contains(" - ")) {
                val parts = title.split(" - ")
                if (parts.size >= 2) {
                    artist = cleanArtist(parts.first())
                    title = cleanTitle(parts.drop(1).joinToString(" - "))
                }
            }
            return CleanEntity(title = title, primaryArtist = artist)
        }

        fun cacheKey(title: String, artist: String): String =
            "${title.trim().lowercase()}|${artist.trim().lowercase()}"

        private fun normalizeForMatch(s: String): String = s
            .lowercase()
            .replace(Regex("""[\(\[\{][^\)\]\}]*[\)\]\}]"""), "")
            .replace(Regex("""[^\w\s]"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim()

        private fun jaccardOverlap(a: String, b: String): Double {
            val setA = a.split(' ').filter { it.isNotEmpty() }.toSet()
            val setB = b.split(' ').filter { it.isNotEmpty() }.toSet()
            if (setA.isEmpty() || setB.isEmpty()) return 0.0
            val intersection = setA.intersect(setB).size
            val union = setA.union(setB).size
            return if (union == 0) 0.0 else intersection.toDouble() / union.toDouble()
        }

        fun pickBestMatch(
            candidates: List<OnlineSong>,
            localTitle: String,
            localArtist: String,
            localDurationMs: Int? = null,
        ): OnlineSong? {
            val filtered = candidates
                .filter { it.videoType != VIDEO_TYPE_PODCAST }
                .sortedBy {
                    when (it.videoType) {
                        VIDEO_TYPE_ALBUM -> 0
                        VIDEO_TYPE_OMV -> 1
                        else -> 2
                    }
                }
            val normLocalTitle = normalizeForMatch(localTitle)
            val normLocalArtist = normalizeForMatch(localArtist)

            for (cand in filtered) {
                val normCandTitle = normalizeForMatch(cand.title)
                val titlePass = normCandTitle.contains(normLocalTitle) ||
                    normLocalTitle.contains(normCandTitle) ||
                    jaccardOverlap(normCandTitle, normLocalTitle) >= 0.6
                if (!titlePass) continue

                if (normLocalArtist.isNotEmpty()) {
                    val normCandArtist = normalizeForMatch(cand.artist.orEmpty())
                    val artistPass = normCandArtist.contains(normLocalArtist) ||
                        normLocalArtist.contains(normCandArtist)
                    if (!artistPass) continue
                }

                if (localDurationMs != null && localDurationMs > 0 &&
                    cand.durationMs != null && cand.durationMs > 0 &&
                    abs(cand.durationMs - localDurationMs) > 10_000
                ) {
                    continue
                }
                return cand
            }
            return null
        }
    }
}
