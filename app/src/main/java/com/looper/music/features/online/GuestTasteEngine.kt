package com.looper.music.features.online

import com.looper.music.data.db.PlayEventDao
import com.looper.music.data.db.PlayEventEntity
import com.looper.music.data.db.SongDao
import com.looper.music.data.db.SongEntity
import com.looper.music.data.scanner.songFullPlays
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

@Serializable
data class GuestTasteProfile(
    val topArtists: List<TasteSeed> = emptyList(),
    val topSongs: List<TasteSeed> = emptyList(),
    val dominantGenres: List<String> = emptyList(),
    val primaryLanguageScript: String = "Latin",
    val generatedAtMs: Long = System.currentTimeMillis(),
    val coldStartLevel: Int = 0,
) {
    val isEmpty: Boolean
        get() = topArtists.isEmpty() && topSongs.isEmpty()
}

/**
 * Pure on-device scoring engine translating offline library metadata & listening signals
 * into a [GuestTasteProfile] with 4-tier cold-start ladder, 14-day play decay, 90-day
 * favorite decay, skip penalty (`duration > 30s && listened < 30s`), and Unicode script detection.
 */
@Singleton
class GuestTasteEngine @Inject constructor(
    private val songDao: SongDao,
    private val playEventDao: PlayEventDao,
    private val notInterestedStore: NotInterestedStore,
) {
    suspend fun computeProfile(nowMs: Long = System.currentTimeMillis()): GuestTasteProfile =
        withContext(Dispatchers.Default) {
            notInterestedStore.load()
            val total = songDao.count()
            if (total == 0) {
                return@withContext GuestTasteProfile(generatedAtMs = nowMs, coldStartLevel = 0)
            }
            val songs = songDao.getAllSongs()
            val playEvents = playEventDao.getAll()
            computeFromData(
                songs = songs,
                playEvents = playEvents,
                nowMs = nowMs,
                isSongHidden = notInterestedStore::isSongHidden,
                isArtistBlocked = notInterestedStore::isArtistBlocked,
            )
        }

    companion object {
        private val GENRE_SPLIT = Regex("""[;,/\u0000]""")
        private val NUMERIC_GENRE = Regex("""^\(?\d+\)?$""")

        fun computeFromData(
            songs: List<SongEntity>,
            playEvents: List<PlayEventEntity> = emptyList(),
            nowMs: Long = System.currentTimeMillis(),
            isSongHidden: (String) -> Boolean = { false },
            isArtistBlocked: (String?) -> Boolean = { false },
        ): GuestTasteProfile {
            if (songs.isEmpty()) {
                return GuestTasteProfile(generatedAtMs = nowMs, coldStartLevel = 0)
            }

            // 1. Tally skips in last 90 days: duration > 30s && listened < 30s, excluding active play.
            val ninetyDaysAgoMs = nowMs - 90L * 24L * 3_600_000L
            val skipCounts = mutableMapOf<String, Int>()
            for (event in playEvents) {
                if (event.playedAt < ninetyDaysAgoMs) continue
                val dur = event.durationMs ?: 0L
                if (dur > 0L && nowMs - event.playedAt < dur) continue
                if (dur > 30_000L && event.listenedMs < 30_000L) {
                    skipCounts[event.songPath] = (skipCounts[event.songPath] ?: 0) + 1
                }
            }

            val artistSongScoreSum = mutableMapOf<String, Double>()
            val artistDistinctSongs = mutableMapOf<String, Int>()
            val artistSpellingCounts = mutableMapOf<String, MutableMap<String, Int>>()

            val onlineSeeds = mutableListOf<TasteSeed>()
            val scoredLocalSongs = mutableListOf<TasteSeed>()

            val genreCounts = mutableMapOf<String, Int>()
            val genreSpellingCounts = mutableMapOf<String, MutableMap<String, Int>>()
            val scriptWeights = mutableMapOf<UnicodeScript, Double>()
            var totalScriptWeight = 0.0
            var totalFullPlays = 0.0

            for (song in songs) {
                val isOnline = song.path.startsWith("yt:")
                val clean = OfflineOnlineResolver.cleanEntity(song.title, song.artist)
                val primaryArtist = clean.primaryArtist
                val artistKey = primaryArtist.lowercase()

                if (!song.genre.isNullOrBlank()) {
                    for (rawG in song.genre.split(GENRE_SPLIT)) {
                        val g = rawG.trim()
                        val lowerG = g.lowercase()
                        if (lowerG.isEmpty() ||
                            lowerG == "unknown" ||
                            lowerG == "other" ||
                            lowerG == "general" ||
                            lowerG == "misc" ||
                            lowerG == "genre" ||
                            NUMERIC_GENRE.matches(g)
                        ) {
                            continue
                        }
                        genreCounts[lowerG] = (genreCounts[lowerG] ?: 0) + 1
                        val spMap = genreSpellingCounts.getOrPut(lowerG) { mutableMapOf() }
                        spMap[g] = (spMap[g] ?: 0) + 1
                    }
                }

                val plays = songFullPlays(song)
                totalFullPlays += plays

                val script = UnicodeScript.detect("${song.title} ${song.artist.orEmpty()}")
                val sWeight = max(1.0, plays)
                scriptWeights[script] = (scriptWeights[script] ?: 0.0) + sWeight
                totalScriptWeight += sWeight

                val recent = song.lastPlayed?.let { lp ->
                    val ageMinutes = max(0.0, (nowMs - lp).toDouble() / 60_000.0)
                    0.5.pow(ageMinutes / (14.0 * 1440.0))
                } ?: 0.0

                val dateRef = song.lastPlayed ?: song.dateAdded
                val favAgeMinutes = max(0.0, (nowMs - dateRef).toDouble() / 60_000.0)
                val favDecay = 0.5.pow(favAgeMinutes / (90.0 * 1440.0))
                val fav = if (song.isFavorite) 1.0 else 0.0
                val skips = skipCounts[song.path] ?: 0

                val songScore = if (song.playCount == 0 && song.totalListenedMs == 0L && !song.isFavorite) {
                    0.5
                } else {
                    val raw = 1.5 * ln(1.0 + plays) * recent + 5.0 * fav * favDecay - 0.5 * min(skips, 10)
                    max(0.0, raw)
                }

                if (artistKey.isNotEmpty()) {
                    artistSongScoreSum[artistKey] = (artistSongScoreSum[artistKey] ?: 0.0) + songScore
                    artistDistinctSongs[artistKey] = (artistDistinctSongs[artistKey] ?: 0) + 1
                    val spMap = artistSpellingCounts.getOrPut(artistKey) { mutableMapOf() }
                    spMap[primaryArtist] = (spMap[primaryArtist] ?: 0) + 1
                }

                if (isOnline) {
                    val vId = song.path.removePrefix("yt:").trim()
                    if (vId.isNotEmpty()) {
                        onlineSeeds += TasteSeed(
                            title = clean.title,
                            artist = primaryArtist,
                            score = songScore,
                            videoId = vId,
                            radioPlaylistId = "RDAMVM$vId",
                        )
                    }
                } else {
                    scoredLocalSongs += TasteSeed(
                        title = clean.title,
                        artist = primaryArtist,
                        score = songScore,
                    )
                }
            }

            val artistSeeds = artistSongScoreSum.entries.map { (artistKey, sum) ->
                val distinctCount = artistDistinctSongs[artistKey] ?: 1
                val breadthBonus = min(distinctCount * 0.2, 3.0)
                val displayArtist = artistSpellingCounts[artistKey]
                    ?.entries
                    ?.maxByOrNull { it.value }
                    ?.key
                    ?: artistKey
                TasteSeed(title = "", artist = displayArtist, score = sum + breadthBonus)
            }.sortedByDescending { it.score }

            onlineSeeds.sortByDescending { it.score }
            scoredLocalSongs.sortByDescending { it.score }

            val candidateSeeds = onlineSeeds + scoredLocalSongs
            val uniqueSeeds = mutableListOf<TasteSeed>()
            val seenKeys = mutableSetOf<String>()
            val artistCountTop5 = mutableMapOf<String, Int>()

            for (s in candidateSeeds) {
                val key = OfflineOnlineResolver.cacheKey(s.title, s.artist)
                if (!seenKeys.add(key)) continue
                val aKey = s.artist.lowercase()
                if (uniqueSeeds.size < 5) {
                    val count = artistCountTop5[aKey] ?: 0
                    if (count >= 2) continue
                    artistCountTop5[aKey] = count + 1
                }
                uniqueSeeds += s
            }

            val filteredSeeds = uniqueSeeds.filter { s ->
                (s.videoId == null || !isSongHidden(s.videoId)) && !isArtistBlocked(s.artist)
            }

            val localCount = songs.count { !it.isRemote }
            val onlineCount = onlineSeeds.size
            val usableSeedsCount = filteredSeeds.count { it.score > 0.0 || it.videoId != null }

            val coldStartLevel = when {
                localCount == 0 && onlineCount == 0 && totalFullPlays == 0.0 -> 0
                usableSeedsCount < 3 -> 1
                totalFullPlays < 20.0 -> 2
                else -> 3
            }

            val dominantGenres = genreCounts.entries
                .sortedByDescending { it.value }
                .take(5)
                .map { e ->
                    genreSpellingCounts[e.key]?.entries?.maxByOrNull { it.value }?.key ?: e.key
                }

            val topNonLatin = scriptWeights.entries
                .filter { it.key != UnicodeScript.LATIN && it.key != UnicodeScript.OTHER }
                .maxByOrNull { it.value }
            val primaryLanguageScript = if (topNonLatin != null && totalScriptWeight > 0.0 &&
                topNonLatin.value / totalScriptWeight >= 0.20
            ) {
                topNonLatin.key.label
            } else {
                "Latin"
            }

            return GuestTasteProfile(
                topArtists = artistSeeds.take(8),
                topSongs = filteredSeeds.take(15),
                dominantGenres = dominantGenres,
                primaryLanguageScript = primaryLanguageScript,
                generatedAtMs = nowMs,
                coldStartLevel = coldStartLevel,
            )
        }
    }
}
