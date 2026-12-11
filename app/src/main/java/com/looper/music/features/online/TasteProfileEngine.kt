package com.looper.music.features.online

import com.looper.music.core.preferences.AppJsonStore
import com.looper.music.data.db.PlayEventDao
import com.looper.music.data.db.SongDao
import com.looper.music.data.settings.SettingsRepository
import com.looper.music.features.analyze.DayPart
import com.looper.music.features.microg.AccountAuth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

typealias TastePlayEventDTO = TastePlayEventDto
typealias TasteSongDTO = TasteSongDto
typealias TasteInputDTO = TasteInputDto

data class TastePlayEventDto(
    val songPath: String,
    val songTitle: String,
    val artist: String? = null,
    val genre: String? = null,
    val durationMs: Long? = null,
    val listenedMs: Long = 0L,
    val playedAtMs: Long,
)

data class TasteSongDto(
    val path: String,
    val title: String,
    val artist: String? = null,
    val genre: String? = null,
    val year: Int? = null,
    val dateAddedMs: Long,
    val isFavorite: Boolean = false,
    val isDownloaded: Boolean = false,
)

@Serializable
data class MoodPickEntry(
    val mood: String,
    val pickedAtMs: Long,
)

data class TasteInputDto(
    val artists: List<String> = emptyList(),
    val genres: List<String> = emptyList(),
    val recentSearches: List<String> = emptyList(),
    val hiddenProfileKeys: Set<String> = emptySet(),
    val moodPicks: List<MoodPickEntry> = emptyList(),
)

@Serializable
data class TasteProfileCluster(
    val key: String,
    val dominantGenre: String,
    val script: String,
    val score: Double,
    val topArtists: List<String>,
    val topGenres: List<String>,
    val topOnlineSeedIds: List<String>,
) {
    val displayTitle: String
        get() = when {
            dominantGenre.isNotEmpty() &&
                !dominantGenre.equals("general", ignoreCase = true) &&
                !dominantGenre.equals("unknown", ignoreCase = true) -> "Mix: $dominantGenre"
            script.isNotEmpty() &&
                !script.equals("latin", ignoreCase = true) &&
                !script.equals("other", ignoreCase = true) -> "Mix: $script"
            else -> "Mix: Music"
        }
}

@Serializable
data class TasteProfileSnapshot(
    val builtAtMs: Long,
    val topArtists: List<String>,
    val topOnlineIds: List<String>,
    val recentSearches: List<String>,
    val genres: List<String>,
    val profiles: List<TasteProfileCluster>,
    val artistScores: Map<String, Double>,
    val risingArtists: List<String> = emptyList(),
    val dayPartArtists: List<String> = emptyList(),
    val fadingArtists: List<String> = emptyList(),
    val traitScores: Map<String, Double> = emptyMap(),
    val risingTraits: List<String> = emptyList(),
    val dayPartTraits: List<String> = emptyList(),
    val fadingTraits: List<String> = emptyList(),
    val artistGenres: Map<String, String> = emptyMap(),
) {
    val isEmpty: Boolean
        get() = topArtists.isEmpty() &&
            topOnlineIds.isEmpty() &&
            recentSearches.isEmpty() &&
            genres.isEmpty() &&
            profiles.isEmpty()

    fun traitsOf(song: OnlineSong): Set<String> = SongTraits.songTraits(
        title = song.title,
        album = song.album,
        artistGenre = artistGenres[song.artist?.trim()],
    )

    fun traitQueries(max: Int = 3): List<String> {
        val language = traitScores.entries
            .filter { it.key.startsWith("lang:") }
            .sortedByDescending { it.value }
            .firstNotNullOfOrNull { SongTraits.languageWord(it.key) }
        val faded = fadingTraits.toSet()
        val ordered = linkedSetOf<String>().apply {
            addAll(risingTraits)
            addAll(dayPartTraits)
            addAll(traitScores.entries.sortedByDescending { it.value }.map { it.key })
        }.filterNot { it in faded }
        return ordered.mapNotNull { SongTraits.traitQuery(it, language = language) }.take(max)
    }

    fun isStaleAt(nowMs: Long = System.currentTimeMillis()): Boolean {
        val zone = ZoneId.systemDefault()
        val thenHour = Instant.ofEpochMilli(builtAtMs).atZone(zone).hour
        val nowHour = Instant.ofEpochMilli(nowMs).atZone(zone).hour
        return DayPart.fromHour(nowHour) != DayPart.fromHour(thenHour)
    }
}

/**
 * Pure taste profile engine (`taste_profile_v2`):
 * - Extracts [SongTraits] (`genre:`, `mood:`, `type:`, `lang:`)
 * - Tracks `rising`, `dayPart`, and `fading` artists & traits
 * - Forms up to 4 multi-taste clusters
 * - Reserves **20% exploration holdback** in [rankCandidates]
 */
object TasteProfileEngine {
    private val CREDIT_SEPARATOR = Regex(
        """\s*[;/\\&,]\s*|\s+(?:feat\.?|ft\.?|featuring|and|with|x)\s+""",
        RegexOption.IGNORE_CASE,
    )
    private val TITLE_GUESTS = Regex(
        """[(\[]\s*(?:feat\.?|ft\.?|featuring|with)\s+([^)\]]+)[)\]]|\s(?:feat\.?|ft\.?|featuring)\s+(.+)$""",
        RegexOption.IGNORE_CASE,
    )

    private fun splitCredits(raw: String): List<String> =
        raw.split(CREDIT_SEPARATOR).map { it.trim() }.filter { it.isNotEmpty() }

    fun splitArtistCredits(artist: String?, title: String): List<String> {
        val a = artist?.trim().orEmpty()
        val out = mutableListOf<String>()
        if (a.isNotEmpty()) {
            out += a
            out += splitCredits(a)
        }
        for (match in TITLE_GUESTS.findAll(title)) {
            val group = match.groupValues[1].ifEmpty { match.groupValues[2] }
            out += splitCredits(group)
        }
        return out
    }

    fun computeTasteProfile(
        events: List<TastePlayEventDto>,
        songs: List<TasteSongDto>,
        taste: TasteInputDto,
        nowMs: Long = System.currentTimeMillis(),
    ): TasteProfileSnapshot {
        val halfLifeDays = 14.0
        val likedBonus = 3.0
        val downloadBonus = 2.0
        val localSongBase = 0.4
        val recentLocalBonus = 0.5
        val artistCapLocal = 8.0

        val zone = ZoneId.systemDefault()
        val nowPart = DayPart.fromHour(Instant.ofEpochMilli(nowMs).atZone(zone).hour)

        val songScores = mutableMapOf<String, Double>()
        val artistScores = mutableMapOf<String, Double>()
        val artistGenresMap = mutableMapOf<String, MutableMap<String, Int>>()
        val artistScriptsMap = mutableMapOf<String, MutableMap<UnicodeScript, Int>>()
        val artistOnlineSongs = mutableMapOf<String, MutableList<String>>()

        fun creditNames(artistName: String?, title: String): List<String> {
            if (artistName.isNullOrBlank()) return emptyList()
            val names = splitArtistCredits(artistName, title).toMutableSet()
            if (names.size > 1) names.remove(artistName.trim())
            return names.map { it.trim() }.filter { it.isNotEmpty() }
        }

        fun creditArtist(artistName: String?, title: String, weight: Double) {
            if (weight <= 0.0) return
            for (name in creditNames(artistName, title)) {
                artistScores[name] = (artistScores[name] ?: 0.0) + weight
            }
        }

        val weekArtists = mutableMapOf<String, Double>()
        val weekPlays = mutableMapOf<String, Int>()
        val partArtists = mutableMapOf<String, Double>()
        val partPlays = mutableMapOf<String, Int>()
        val skips = mutableMapOf<String, Int>()
        val fullPlays = mutableMapOf<String, Int>()

        val traitScores = mutableMapOf<String, Double>()
        val weekTraits = mutableMapOf<String, Double>()
        val weekTraitPlays = mutableMapOf<String, Int>()
        val partTraits = mutableMapOf<String, Double>()
        val partTraitPlays = mutableMapOf<String, Int>()
        val traitSkips = mutableMapOf<String, Int>()
        val traitFull = mutableMapOf<String, Int>()

        fun creditTraits(traits: Iterable<String>, w: Double) {
            for (tr in traits) {
                traitScores[tr] = (traitScores[tr] ?: 0.0) + w
            }
        }

        val genreVotes = mutableMapOf<String, MutableMap<String, Int>>()
        fun voteGenre(artist: String?, genre: String?) {
            val a = artist?.trim()
            val g = genre?.trim()
            if (a.isNullOrEmpty() || g.isNullOrEmpty()) return
            val map = genreVotes.getOrPut(a) { mutableMapOf() }
            map[g] = (map[g] ?: 0) + 1
        }

        songs.forEach { voteGenre(it.artist, it.genre) }
        events.forEach { voteGenre(it.artist, it.genre) }
        val artistGenre = genreVotes.mapValues { (_, votes) ->
            votes.entries.maxByOrNull { it.value }?.key.orEmpty()
        }

        fun traitsFor(title: String, genre: String?, artist: String?): Set<String> =
            SongTraits.songTraits(
                title = title,
                genre = genre,
                artistGenre = artistGenre[artist?.trim()],
            )

        fun <K> bump(m: MutableMap<K, Int>, k: K) {
            m[k] = (m[k] ?: 0) + 1
        }

        fun recordArtistMetadata(artistName: String?, title: String, genre: String?, path: String) {
            if (artistName.isNullOrBlank()) return
            val clean = artistName.trim()
            if (!genre.isNullOrBlank()) {
                val gMap = artistGenresMap.getOrPut(clean) { mutableMapOf() }
                val g = genre.trim()
                gMap[g] = (gMap[g] ?: 0) + 1
            }
            val script = UnicodeScript.detect(title)
            val sMap = artistScriptsMap.getOrPut(clean) { mutableMapOf() }
            sMap[script] = (sMap[script] ?: 0) + 1
            if (path.startsWith("yt:")) {
                artistOnlineSongs.getOrPut(clean) { mutableListOf() }.add(path.removePrefix("yt:"))
            }
        }

        // 1. Process play events
        for (e in events) {
            recordArtistMetadata(e.artist, e.songTitle, e.genre, e.songPath)
            val ageMinutes = max(0.0, (nowMs - e.playedAtMs).toDouble() / 60_000.0)
            val ageDays = ageMinutes / 1440.0
            val dur = e.durationMs ?: 0L
            val listened = e.listenedMs
            if (listened == 0L && ageMinutes < 15.0) continue

            val names = creditNames(e.artist, e.songTitle)
            val traits = traitsFor(e.songTitle, e.genre, e.artist)

            if (dur > 0L && listened < 30_000L) {
                songScores[e.songPath] = (songScores[e.songPath] ?: 0.0) - 0.3
                if (ageDays < 14.0) {
                    names.forEach { bump(skips, it) }
                    traits.forEach { bump(traitSkips, it) }
                }
            } else {
                val heard = if (dur > 0L && listened > 0L) {
                    (listened.toDouble() / dur.toDouble()).coerceIn(0.1, 1.0)
                } else {
                    0.5
                }
                val w = 0.5.pow(ageDays / halfLifeDays) * heard
                songScores[e.songPath] = (songScores[e.songPath] ?: 0.0) + w
                creditArtist(e.artist, e.songTitle, w)
                creditTraits(traits, w)
                val eventPart = DayPart.fromHour(Instant.ofEpochMilli(e.playedAtMs).atZone(zone).hour)
                val inPart = eventPart == nowPart
                for (tr in traits) {
                    if (ageDays < 14.0) bump(traitFull, tr)
                    if (ageDays < 7.0) {
                        weekTraits[tr] = (weekTraits[tr] ?: 0.0) + w
                        bump(weekTraitPlays, tr)
                    }
                    if (ageDays < 30.0 && inPart) {
                        partTraits[tr] = (partTraits[tr] ?: 0.0) + w
                        bump(partTraitPlays, tr)
                    }
                }
                for (n in names) {
                    if (ageDays < 14.0) bump(fullPlays, n)
                    if (ageDays < 7.0) {
                        weekArtists[n] = (weekArtists[n] ?: 0.0) + w
                        bump(weekPlays, n)
                    }
                    if (ageDays < 30.0 && inPart) {
                        partArtists[n] = (partArtists[n] ?: 0.0) + w
                        bump(partPlays, n)
                    }
                }
            }
        }

        // 2. Process songs (favorites, downloads, local collection)
        val localCounts = mutableMapOf<String, Int>()
        for (s in songs) {
            recordArtistMetadata(s.artist, s.title, s.genre, s.path)
            if (s.isFavorite) {
                songScores[s.path] = (songScores[s.path] ?: 0.0) + likedBonus
                creditArtist(s.artist, s.title, likedBonus)
                creditTraits(traitsFor(s.title, s.genre, s.artist), likedBonus)
            }
            if (s.isDownloaded) {
                songScores[s.path] = (songScores[s.path] ?: 0.0) + downloadBonus
                creditArtist(s.artist, s.title, downloadBonus)
                creditTraits(traitsFor(s.title, s.genre, s.artist), downloadBonus)
            }
            if (!s.path.startsWith("yt:") && !s.path.startsWith("src:")) {
                val ageDays = (nowMs - s.dateAddedMs) / (24.0 * 3_600_000.0)
                val songCredit = localSongBase + if (ageDays < 30.0) recentLocalBonus else 0.0
                songScores[s.path] = (songScores[s.path] ?: 0.0) + songCredit
                if (!s.artist.isNullOrBlank()) {
                    val a = s.artist.trim()
                    localCounts[a] = (localCounts[a] ?: 0) + 1
                }
            }
        }

        // 3. Local songs per artist credit (0.4 each, capped at 8.0)
        for ((artist, count) in localCounts) {
            creditArtist(artist, "", min(count * localSongBase, artistCapLocal))
        }

        // 4. Rising, dayPart, and fading artists
        val allTotal = max(artistScores.values.sum(), 1e-9)
        val weekTotal = max(weekArtists.values.sum(), 1e-9)
        val risingArtists = weekArtists.entries
            .filter { e ->
                (weekPlays[e.key] ?: 0) >= 2 &&
                    e.value / weekTotal >= 1.5 * (artistScores[e.key] ?: 0.0) / allTotal
            }
            .sortedByDescending { it.value }
            .take(5)
            .map { it.key }

        val dayPartArtists = partArtists.entries
            .filter { (partPlays[it.key] ?: 0) >= 2 }
            .sortedByDescending { it.value }
            .take(5)
            .map { it.key }

        val fadingArtists = skips.entries
            .filter { it.value >= 3 && it.value > 2 * (fullPlays[it.key] ?: 0) }
            .map { it.key }
        val fadingLower = fadingArtists.map { it.lowercase() }.toSet()

        for (pick in taste.moodPicks) {
            val ageDays = max(0.0, (nowMs - pick.pickedAtMs).toDouble() / (24.0 * 3_600_000.0))
            val w = 0.5.pow(ageDays / halfLifeDays)
            val moods = SongTraits.moodsIn(pick.mood)
            val moodTraits = if (moods.isEmpty()) {
                listOf("mood:${pick.mood.trim().lowercase()}")
            } else {
                moods.map { "mood:$it" }
            }
            creditTraits(moodTraits, w)
        }

        val traitTotal = max(traitScores.values.sum(), 1e-9)
        val weekTraitTotal = max(weekTraits.values.sum(), 1e-9)
        val risingTraits = weekTraits.entries
            .filter { e ->
                (weekTraitPlays[e.key] ?: 0) >= 2 &&
                    e.value / weekTraitTotal >= 1.5 * (traitScores[e.key] ?: 0.0) / traitTotal
            }
            .sortedByDescending { it.value }
            .take(6)
            .map { it.key }

        val dayPartTraits = partTraits.entries
            .filter { (partTraitPlays[it.key] ?: 0) >= 2 }
            .sortedByDescending { it.value }
            .take(6)
            .map { it.key }

        val fadingTraits = traitSkips.entries
            .filter { it.value >= 3 && it.value > 2 * (traitFull[it.key] ?: 0) }
            .map { it.key }

        // 5. Merge played + stated artists
        val playedArtists = (risingArtists + artistScores.entries
            .sortedByDescending { it.value }
            .map { it.key }
            .filterNot { it in risingArtists })
            .filterNot { it.lowercase() in fadingLower }
            .take(8)

        val topArtists = mutableListOf<String>()
        val seenArtists = mutableSetOf<String>()
        val maxIter = max(playedArtists.size, taste.artists.size)
        for (i in 0 until maxIter) {
            for (list in listOf(playedArtists, taste.artists)) {
                if (i < list.size && seenArtists.add(list[i].lowercase())) {
                    topArtists += list[i]
                }
            }
        }

        val topOnlineIds = songScores.entries
            .filter { it.key.startsWith("yt:") && it.value > 0.0 }
            .sortedByDescending { it.value }
            .take(10)
            .map { it.key.removePrefix("yt:") }

        // 6. Clusters: (dominant genre, language script), up to 4 clusters
        val clusterScores = mutableMapOf<String, Double>()
        val clusterArtists = mutableMapOf<String, MutableList<String>>()
        val clusterGenres = mutableMapOf<String, MutableMap<String, Int>>()
        val clusterOnlineSongs = mutableMapOf<String, MutableSet<String>>()
        val clusterInfo = mutableMapOf<String, Pair<String, String>>()

        for ((artist, score) in artistScores) {
            val gMap = artistGenresMap[artist].orEmpty()
            val dominantGenre = when {
                gMap.isNotEmpty() -> gMap.entries.maxByOrNull { it.value }?.key ?: "General"
                taste.genres.isNotEmpty() -> taste.genres.first()
                else -> "General"
            }
            val sMap = artistScriptsMap[artist].orEmpty()
            val dominantScript = if (sMap.isNotEmpty()) {
                sMap.entries.maxByOrNull { it.value }?.key ?: UnicodeScript.detect(artist)
            } else {
                UnicodeScript.detect(artist)
            }
            val scriptLabel = dominantScript.label
            val clusterKey = "$dominantGenre · $scriptLabel"

            clusterScores[clusterKey] = (clusterScores[clusterKey] ?: 0.0) + score
            clusterArtists.getOrPut(clusterKey) { mutableListOf() }.add(artist)
            clusterInfo[clusterKey] = dominantGenre to scriptLabel

            if (gMap.isNotEmpty()) {
                val cg = clusterGenres.getOrPut(clusterKey) { mutableMapOf() }
                gMap.forEach { (g, count) -> cg[g] = (cg[g] ?: 0) + count }
            }
            artistOnlineSongs[artist]?.let { online ->
                clusterOnlineSongs.getOrPut(clusterKey) { mutableSetOf() }.addAll(online)
            }
        }

        val sortedClusters = clusterScores.entries.sortedByDescending { it.value }
        val bestScore = sortedClusters.firstOrNull()?.value ?: 0.0
        val threshold = bestScore * 0.1

        val profiles = mutableListOf<TasteProfileCluster>()
        for (entry in sortedClusters) {
            if (entry.value < threshold && profiles.isNotEmpty()) break
            if (entry.key in taste.hiddenProfileKeys) continue
            val (domGenre, scriptLabel) = clusterInfo[entry.key] ?: continue
            val artistsInCluster = clusterArtists[entry.key].orEmpty()
                .sortedByDescending { artistScores[it] ?: 0.0 }
            val topG = clusterGenres[entry.key].orEmpty().entries
                .sortedByDescending { it.value }
                .take(5)
                .map { it.key }
            profiles += TasteProfileCluster(
                key = entry.key,
                dominantGenre = domGenre,
                script = scriptLabel,
                score = entry.value,
                topArtists = artistsInCluster.take(5),
                topGenres = topG.ifEmpty { listOf(domGenre) },
                topOnlineSeedIds = clusterOnlineSongs[entry.key].orEmpty().take(5),
            )
            if (profiles.size >= 4) break
        }

        return TasteProfileSnapshot(
            builtAtMs = nowMs,
            topArtists = topArtists.take(8),
            topOnlineIds = topOnlineIds,
            recentSearches = taste.recentSearches.take(5),
            genres = taste.genres,
            profiles = profiles,
            artistScores = artistScores,
            risingArtists = risingArtists,
            dayPartArtists = dayPartArtists,
            fadingArtists = fadingArtists,
            traitScores = traitScores,
            risingTraits = risingTraits,
            dayPartTraits = dayPartTraits,
            fadingTraits = fadingTraits,
            artistGenres = artistGenre,
        )
    }

    /**
     * Ranks candidates using artist affinity, seed match, trends, trait fit, and recent play
     * penalty, holding back **20%** of slots for exploration.
     */
    fun rankCandidates(
        candidates: List<OnlineSong>,
        profile: TasteProfileSnapshot,
        recentPaths: Set<String> = emptySet(),
        blockedArtists: Set<String> = emptySet(),
        hiddenSongs: Set<String> = emptySet(),
        limit: Int = 30,
    ): List<OnlineSong> {
        val cleanBlocked = blockedArtists.map { it.trim().lowercase() }.toSet()
        val profileTopArtistsLower = profile.topArtists.map { it.trim().lowercase() }.toSet()
        val rising = profile.risingArtists.map { it.trim().lowercase() }.toSet()
        val dayPart = profile.dayPartArtists.map { it.trim().lowercase() }.toSet()
        val fading = profile.fadingArtists.map { it.trim().lowercase() }.toSet()
        val maxTrait = max(1.0, profile.traitScores.values.maxOrNull() ?: 1.0)
        val risingTraits = profile.risingTraits.toSet()
        val partTraits = profile.dayPartTraits.toSet()
        val fadingTraits = profile.fadingTraits.toSet()
        val maxScore = max(1.0, profile.artistScores.values.maxOrNull() ?: 1.0)

        data class ScoredCandidate(
            val song: OnlineSong,
            val score: Double,
            val isProfileArtist: Boolean,
        )

        val scored = mutableListOf<ScoredCandidate>()
        val seenKeys = mutableSetOf<String>()

        for (song in candidates) {
            if (song.videoId in hiddenSongs) continue
            val artistLower = song.artist?.trim()?.lowercase()
            if (artistLower != null && artistLower in cleanBlocked) continue

            val normTitle = OfflineOnlineResolver.normalizeTitle(song.title)
            val dedupeKey = "$normTitle|${artistLower.orEmpty()}"
            if (!seenKeys.add(dedupeKey)) continue

            val rawArtistScore = if (artistLower != null) {
                profile.artistScores[song.artist] ?: profile.artistScores[artistLower] ?: 0.0
            } else 0.0
            val artistAffinity = (rawArtistScore / maxScore).coerceIn(0.0, 1.0)

            val isProfile = artistLower != null &&
                artistLower !in fading &&
                (artistLower in profileTopArtistsLower || artistLower in rising)
            val profileMatch = if (isProfile) 0.5 else 0.0
            val heardPenalty = if (song.path in recentPaths) 1.0 else 0.0
            val trend = (if (artistLower != null && artistLower in rising) 0.4 else 0.0) +
                (if (artistLower != null && artistLower in dayPart) 0.25 else 0.0) -
                (if (artistLower != null && artistLower in fading) 0.6 else 0.0)

            val traits = profile.traitsOf(song)
            var traitFit = 0.0
            if (traits.isNotEmpty()) {
                var lang = 0.0
                var other = 0.0
                for (tr in traits) {
                    val fit = ((profile.traitScores[tr] ?: 0.0) / maxTrait).coerceIn(0.0, 1.0)
                    if (tr.startsWith("lang:")) {
                        lang = max(lang, fit)
                    } else {
                        other += fit
                    }
                }
                traitFit = 0.25 * lang + 0.5 * min(1.0, other / 2.0)
                if (traits.any { it in risingTraits }) traitFit += 0.2
                if (traits.any { it in partTraits }) traitFit += 0.15
                if (traits.any { it in fadingTraits }) traitFit -= 0.4
            }

            val totalScore = artistAffinity + profileMatch + trend + traitFit - heardPenalty
            scored += ScoredCandidate(song = song, score = totalScore, isProfileArtist = isProfile)
        }

        val profileSongs = scored.filter { it.isProfileArtist }.sortedByDescending { it.score }
        val exploreSongs = scored.filterNot { it.isProfileArtist }.sortedByDescending { it.score }

        val exploreCount = (limit * 0.2).roundToInt()
        val profileCount = (limit - exploreCount).coerceAtLeast(0)

        val selected = mutableListOf<OnlineSong>()
        val selectedIds = mutableSetOf<String>()

        fun pick(list: List<ScoredCandidate>, n: Int) {
            var added = 0
            for (item in list) {
                if (added >= n) break
                if (selectedIds.add(item.song.videoId)) {
                    selected += item.song
                    added++
                }
            }
        }

        pick(profileSongs, profileCount)
        pick(exploreSongs, exploreCount)

        if (selected.size < limit) {
            for (item in profileSongs + exploreSongs) {
                if (selected.size >= limit) break
                if (selectedIds.add(item.song.videoId)) {
                    selected += item.song
                }
            }
        }
        return selected
    }
}

/**
 * Persists `taste_profile_v2`, hidden taste profiles, and mood picks, rebuilding every
 * 3 play events or when stale (> 6h or DayPart changed).
 */
@Singleton
class TasteProfileStore @Inject constructor(
    private val songDao: SongDao,
    private val playEventDao: PlayEventDao,
    private val jsonStore: AppJsonStore,
    private val accountAuth: AccountAuth,
    private val accountDataSync: AccountDataSync,
    private val settingsRepository: SettingsRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _revision = MutableStateFlow(0)
    val revision: StateFlow<Int> = _revision.asStateFlow()

    @Volatile
    private var playEventsSinceLastBuild = 0

    @Volatile
    private var cached: TasteProfileSnapshot? = null

    @Volatile
    private var dirty = false

    private var rebuildJob: Job? = null

    fun onPlayEventRecorded() {
        playEventsSinceLastBuild++
        if (playEventsSinceLastBuild >= PLAYS_PER_REBUILD) {
            invalidate()
            rebuildJob?.cancel()
            rebuildJob = scope.launch {
                delay(20_000L)
                runCatching { getOrBuild() }
            }
        }
    }

    fun invalidate() {
        cached = null
        dirty = true
    }

    suspend fun getOrBuild(force: Boolean = false): TasteProfileSnapshot {
        val now = System.currentTimeMillis()
        val mustForce = force || dirty

        val mem = cached
        if (!mustForce &&
            mem != null &&
            now - mem.builtAtMs < FRESH_DURATION_MS &&
            !mem.isStaleAt(now) &&
            playEventsSinceLastBuild < PLAYS_PER_REBUILD
        ) {
            return mem
        }

        if (!mustForce && playEventsSinceLastBuild < PLAYS_PER_REBUILD) {
            val saved = jsonStore.getJson<TasteProfileSnapshot>(CACHE_KEY)
            if (saved != null && now - saved.builtAtMs < FRESH_DURATION_MS && !saved.isStaleAt(now)) {
                cached = saved
                return saved
            }
        }

        return rebuild()
    }

    suspend fun recordMoodPick(mood: String) {
        val existing = jsonStore.getJson<List<MoodPickEntry>>(MOOD_PICKS_KEY).orEmpty()
        val updated = (existing + MoodPickEntry(mood = mood, pickedAtMs = System.currentTimeMillis())).takeLast(60)
        jsonStore.putJson(MOOD_PICKS_KEY, updated)
        invalidate()
    }

    suspend fun getHiddenProfiles(): Set<String> =
        jsonStore.getJson<List<String>>(HIDDEN_PROFILES_KEY).orEmpty().toSet()

    suspend fun hideProfile(key: String) {
        val set = getHiddenProfiles().toMutableSet()
        if (set.add(key)) {
            jsonStore.putJson(HIDDEN_PROFILES_KEY, set.toList())
            invalidate()
        }
    }

    suspend fun unhideProfile(key: String) {
        val set = getHiddenProfiles().toMutableSet()
        if (set.remove(key)) {
            jsonStore.putJson(HIDDEN_PROFILES_KEY, set.toList())
            invalidate()
        }
    }

    private suspend fun rebuild(): TasteProfileSnapshot = withContext(Dispatchers.Default) {
        val events = playEventDao.getAll().take(3_000)
        val songs = songDao.getAllSongs()
        val cfg = settingsRepository.settings.first()
        val searches = jsonStore.getJson<List<String>>("recent_searches").orEmpty()
        val hiddenKeys = getHiddenProfiles()
        val moodPicks = jsonStore.getJson<List<MoodPickEntry>>(MOOD_PICKS_KEY).orEmpty()
        val statedArtists = jsonStore.getJson<List<String>>("taste_artists").orEmpty()
        val statedGenres = jsonStore.getJson<List<String>>("taste_genres").orEmpty()

        val useAccount = accountAuth.signedIn && cfg.useAccount
        val accHistory = if (useAccount) accountDataSync.getAccountHistory() else emptyList()
        val accLikes = if (useAccount) accountDataSync.getAccountFavorites() else emptyList()
        val accAlbums = if (useAccount) accountDataSync.getAccountAlbums() else emptyList()
        val accArtists = if (useAccount) accountDataSync.getAccountArtists() else emptyList()

        val likedPaths = accLikes.map { "yt:${it.videoId}" }.toSet()
        val localEventPaths = events.map { it.songPath }.toSet()
        val now = System.currentTimeMillis()

        val eventDtos = buildList {
            for (e in events) {
                add(
                    TastePlayEventDto(
                        songPath = e.songPath,
                        songTitle = e.songTitle,
                        artist = e.artist,
                        genre = e.genre,
                        durationMs = e.durationMs,
                        listenedMs = e.listenedMs,
                        playedAtMs = e.playedAt,
                    ),
                )
            }
            accHistory.forEachIndexed { idx, s ->
                val p = "yt:${s.videoId}"
                if (p !in localEventPaths) {
                    add(
                        TastePlayEventDto(
                            songPath = p,
                            songTitle = s.title,
                            artist = s.artist,
                            durationMs = s.durationMs?.toLong(),
                            listenedMs = s.durationMs?.toLong() ?: 180_000L,
                            playedAtMs = now - (30L * 60_000L * (idx + 1)),
                        ),
                    )
                }
            }
        }

        val downloadDirs = OnlineDownloader.rememberedDirs(jsonStore, cfg.onlineDownloadDir)
        val songDtos = buildList {
            for (s in songs) {
                add(
                    TasteSongDto(
                        path = s.path,
                        title = s.title,
                        artist = s.artist,
                        genre = s.genre,
                        year = s.year,
                        dateAddedMs = s.dateAdded,
                        isFavorite = s.isFavorite || s.path in likedPaths,
                        isDownloaded = !s.isRemote && downloadDirs.any { d -> d.isNotEmpty() && s.path.startsWith(d) },
                    ),
                )
            }
            val existingPaths = songs.map { it.path }.toSet()
            for (s in accLikes) {
                val p = "yt:${s.videoId}"
                if (p !in existingPaths) {
                    add(
                        TasteSongDto(
                            path = p,
                            title = s.title,
                            artist = s.artist,
                            year = s.year,
                            dateAddedMs = now,
                            isFavorite = true,
                        ),
                    )
                }
            }
        }

        val tasteDto = TasteInputDto(
            artists = (statedArtists + accArtists.map { it.title } + accAlbums.flatMap { it.artists }).distinct(),
            genres = statedGenres,
            recentSearches = searches.take(5),
            hiddenProfileKeys = hiddenKeys,
            moodPicks = moodPicks,
        )

        val snapshot = TasteProfileEngine.computeTasteProfile(eventDtos, songDtos, tasteDto, nowMs = now)
        playEventsSinceLastBuild = 0
        dirty = false
        cached = snapshot
        _revision.value++
        runCatching { jsonStore.putJson(CACHE_KEY, snapshot) }
        snapshot
    }

    companion object {
        private const val CACHE_KEY = "taste_profile_v2"
        private const val HIDDEN_PROFILES_KEY = "hidden_taste_profiles"
        private const val MOOD_PICKS_KEY = "taste_mood_picks"
        private const val FRESH_DURATION_MS = 6L * 3_600_000L
        private const val PLAYS_PER_REBUILD = 3
    }
}
