package com.looper.music.features.analyze

import com.looper.music.data.db.ArtistEntity
import com.looper.music.data.db.PlayEventEntity
import com.looper.music.data.db.SongEntity
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.max
import kotlin.math.roundToInt

enum class DayPart(val label: String) {
    Morning("Morning"),
    Afternoon("Afternoon"),
    Evening("Evening"),
    Night("Night");

    companion object {
        fun fromHour(hour: Int): DayPart = when (hour) {
            in 5..11 -> Morning
            in 12..16 -> Afternoon
            in 17..20 -> Evening
            else -> Night
        }
    }
}

typealias SongStat = SongListenStat
typealias ArtistStat = GroupListenStat
typealias AlbumStat = GroupListenStat
typealias DailyCount = DailyPlayPoint
typealias DayPartCount = DayPartCell

data class SongListenStat(
    val song: SongEntity,
    val score: Double,
    val share: Float,
    val rank: Int = 0,
    val playCount: Int = song.playCount,
    val listenedMs: Long = song.totalListenedMs,
)

data class GroupListenStat(
    val name: String,
    val totalPlays: Int,
    val totalListenedMs: Long,
    val score: Double,
    val share: Float,
    val artPath: String? = null,
    val rank: Int = 0,
    val songCount: Int = 0,
    val artist: String? = null,
    val imageUrl: String? = null,
    val colorArgb: Int = 0,
)

data class GenreStat(
    val name: String,
    val totalPlays: Int,
    val songCount: Int,
    val totalListenedMs: Long,
    val score: Double,
    val fraction: Float,
    val colorArgb: Int,
) {
    companion object {
        val palette: List<Int> = listOf(
            0xFF7AA2FF.toInt(), // blue
            0xFFFF7A9C.toInt(), // pink
            0xFF5FD4A0.toInt(), // green
            0xFFFFC857.toInt(), // amber
            0xFFB18CFF.toInt(), // violet
            0xFF4FC9E0.toInt(), // cyan
        )
        const val OTHER_COLOR_ARGB: Int = 0x40FFFFFF

        fun colorAt(rank: Int): Int = palette[rank % palette.size]
    }
}

data class StreakInfo(
    val currentDays: Int,
    val longestDays: Int,
)

data class DailyPlayPoint(
    val date: LocalDate,
    val plays: Int,
)

data class DayPartCell(
    val weekdayIndex: Int, // 0 = Mon .. 6 = Sun
    val part: DayPart,
    val plays: Int,
)

data class AnalyzeSnapshot(
    val totalPlays: Int = 0,
    val totalListenedMs: Long = 0L,
    val uniqueSongsPlayed: Int = 0,
    val totalSongsInLibrary: Int = 0,
    val libraryExploredFraction: Float = 0f,
    val streaks: StreakInfo = StreakInfo(0, 0),
    val topSongs: List<SongListenStat> = emptyList(),
    val topArtists: List<GroupListenStat> = emptyList(),
    val topAlbums: List<GroupListenStat> = emptyList(),
    val topGenres: List<GroupListenStat> = emptyList(),
    val dailyCounts30d: List<DailyPlayPoint> = emptyList(),
    val activityHeatmap: List<DayPartCell> = emptyList(),
    val peakSlot: DayPartCell? = null,
    val busiestDay: DailyPlayPoint? = null,
    val uniqueLocalPlayed: Int = 0,
    val genreBreakdown: List<GenreStat> = emptyList(),
) {
    val hasHistory: Boolean get() = totalPlays > 0
    val libraryExploredPercent: Int get() = (libraryExploredFraction * 100f).roundToInt().coerceIn(0, 100)
    val topGenreName: String?
        get() = genreBreakdown.firstOrNull()?.takeIf { it.name != "Other" && it.name != "Unknown" }?.name
            ?: topGenres.firstOrNull()?.takeIf { it.name != "Other" && it.name != "Unknown" }?.name
}

object AnalyzeCalculator {
    private const val UNTRACKED_PLAY_CREDIT = 0.5
    private const val FALLBACK_DURATION_MS = 210_000L

    fun listenScore(song: SongEntity, trackedPlays: Int): Double {
        val dur = (song.durationMs?.takeIf { it > 0L } ?: FALLBACK_DURATION_MS)
            .coerceAtLeast(10_000L)
            .toDouble()
        val fullListens = song.totalListenedMs / dur
        val untracked = max(0, song.playCount - trackedPlays)
        return fullListens + untracked * UNTRACKED_PLAY_CREDIT
    }

    fun compute(
        songs: List<SongEntity>,
        rawEvents: List<PlayEventEntity>,
        artists: List<ArtistEntity> = emptyList(),
        totalLocalSongs: Int? = null,
        unknownGenreLabel: String = "Unknown",
    ): AnalyzeSnapshot {
        val events = rawEvents.take(5_000)
        val zone = ZoneId.systemDefault()

        val trackedByPath = mutableMapOf<String, Int>()
        val trackedBySongId = mutableMapOf<Long, Int>()
        for (e in events) {
            if (e.listenedMs > 0L) {
                trackedByPath[e.songPath] = (trackedByPath[e.songPath] ?: 0) + 1
                e.songId?.let { id -> trackedBySongId[id] = (trackedBySongId[id] ?: 0) + 1 }
            }
        }

        val scoreByPath = HashMap<String, Double>(songs.size)
        for (s in songs) {
            if (s.playCount > 0 || s.totalListenedMs > 0L) {
                val tracked = trackedByPath[s.path] ?: trackedBySongId[s.id] ?: 0
                scoreByPath[s.path] = listenScore(s, tracked)
            }
        }
        fun scoreOf(s: SongEntity): Double = scoreByPath[s.path] ?: 0.0

        val playedSongs = songs.filter { it.playCount > 0 || it.totalListenedMs > 0L }
        val scoredSongs = playedSongs.map { it to scoreOf(it) }
            .sortedWith(
                compareByDescending<Pair<SongEntity, Double>> { it.second }
                    .thenByDescending { it.first.playCount }
                    .thenByDescending { it.first.lastPlayed ?: 0L }
            )

        val topSongScore = scoredSongs.firstOrNull()?.second?.coerceAtLeast(0.01) ?: 1.0
        val topSongs = scoredSongs.take(20).mapIndexed { index, (song, score) ->
            SongListenStat(
                song = song,
                score = score,
                share = (score / topSongScore).toFloat().coerceIn(0f, 1f),
                rank = index + 1,
                playCount = song.playCount,
                listenedMs = song.totalListenedMs,
            )
        }

        val artistImageMap = artists.associateBy { it.name }

        fun groupStats(
            cap: Int,
            keySelector: (SongEntity) -> String,
            withArtistImage: Boolean = false,
            withSampleArtist: Boolean = false,
        ): List<GroupListenStat> {
            val grouped = playedSongs.groupBy(keySelector)
            val sorted = grouped.entries.map { (name, group) ->
                val sample = group.firstOrNull { !it.artPath.isNullOrBlank() } ?: group.first()
                val score = group.sumOf(::scoreOf)
                GroupListenStat(
                    name = name,
                    totalPlays = group.sumOf { it.playCount },
                    totalListenedMs = group.sumOf { it.totalListenedMs },
                    score = score,
                    share = 0f,
                    artPath = sample.artPath,
                    songCount = group.size,
                    artist = if (withSampleArtist) sample.artist else null,
                    imageUrl = if (withArtistImage) artistImageMap[name]?.artistImageUrl else null,
                )
            }.sortedWith(compareByDescending<GroupListenStat> { it.score }.thenByDescending { it.totalPlays })
                .take(cap)

            val maxScore = sorted.firstOrNull()?.score?.coerceAtLeast(0.01) ?: 1.0
            return sorted.mapIndexed { idx, item ->
                item.copy(
                    rank = idx + 1,
                    share = (item.score / maxScore).toFloat().coerceIn(0f, 1f),
                )
            }
        }

        val topArtists = groupStats(cap = 8, keySelector = {
            it.artist?.takeIf { a -> a.isNotBlank() } ?: "Unknown Artist"
        }, withArtistImage = true)

        val topAlbums = groupStats(cap = 8, keySelector = {
            it.album?.takeIf { a -> a.isNotBlank() } ?: "Unknown Album"
        }, withSampleArtist = true)

        val (topGenres, genreBreakdown) = computeGenres(playedSongs, ::scoreOf, unknownGenreLabel)

        val eventDates = events.map { Instant.ofEpochMilli(it.playedAt).atZone(zone) }
        val today = LocalDate.now(zone)
        val uniqueDays = eventDates.map { it.toLocalDate() }.toSortedSet()
        val streaks = computeStreaks(uniqueDays, today)

        val countsByDate = eventDates.groupingBy { it.toLocalDate() }.eachCount()
        val daily30 = (29 downTo 0).map { offset ->
            val d = today.minusDays(offset.toLong())
            DailyPlayPoint(d, countsByDate[d] ?: 0)
        }
        val busiestDay = daily30.filter { it.plays > 0 }
            .maxWithOrNull(compareBy<DailyPlayPoint> { it.plays }.thenBy { it.date })

        val cellCounts = mutableMapOf<Pair<Int, DayPart>, Int>()
        for (dt in eventDates) {
            val wd = dt.dayOfWeek.value - 1 // 0..6
            val part = DayPart.fromHour(dt.hour)
            val key = wd to part
            cellCounts[key] = (cellCounts[key] ?: 0) + 1
        }
        val heatmap = (0..6).flatMap { wd ->
            DayPart.entries.map { part ->
                DayPartCell(wd, part, cellCounts[wd to part] ?: 0)
            }
        }
        val peakSlot = heatmap.filter { it.plays > 0 }.maxByOrNull { it.plays }

        val localSongsCount = totalLocalSongs ?: songs.count { !it.isRemote }
        val uniqueLocalPlayed = playedSongs.count { !it.isRemote }
        val explored = if (localSongsCount <= 0) 0f else uniqueLocalPlayed.toFloat() / localSongsCount

        return AnalyzeSnapshot(
            totalPlays = songs.sumOf { it.playCount },
            totalListenedMs = songs.sumOf { it.totalListenedMs },
            uniqueSongsPlayed = playedSongs.size,
            totalSongsInLibrary = localSongsCount,
            libraryExploredFraction = explored.coerceIn(0f, 1f),
            streaks = streaks,
            topSongs = topSongs,
            topArtists = topArtists,
            topAlbums = topAlbums,
            topGenres = topGenres,
            dailyCounts30d = daily30,
            activityHeatmap = heatmap,
            peakSlot = peakSlot,
            busiestDay = busiestDay,
            uniqueLocalPlayed = uniqueLocalPlayed,
            genreBreakdown = genreBreakdown,
        )
    }

    private fun computeGenres(
        playedSongs: List<SongEntity>,
        scoreOf: (SongEntity) -> Double,
        unknownLabel: String,
    ): Pair<List<GroupListenStat>, List<GenreStat>> {
        if (playedSongs.isEmpty()) return emptyList<GroupListenStat>() to emptyList()
        val grouped = playedSongs.groupBy { s ->
            s.genre?.trim()?.takeIf { it.isNotEmpty() } ?: unknownLabel
        }
        val raw = grouped.entries.map { (name, group) ->
            val sample = group.firstOrNull { !it.artPath.isNullOrBlank() } ?: group.first()
            GroupListenStat(
                name = name,
                totalPlays = group.sumOf { it.playCount },
                totalListenedMs = group.sumOf { it.totalListenedMs },
                score = group.sumOf(scoreOf),
                share = 0f,
                artPath = sample.artPath,
                songCount = group.size,
            )
        }.sortedWith(compareByDescending<GroupListenStat> { it.score }.thenByDescending { it.totalPlays })

        val totalScore = raw.sumOf { it.score }.coerceAtLeast(0.01)
        val maxSlices = 6
        val slices = mutableListOf<GenreStat>()
        var otherPlays = 0
        var otherMs = 0L
        var otherScore = 0.0
        var otherSongs = 0

        for (i in raw.indices) {
            val item = raw[i]
            if (i < maxSlices || raw.size == maxSlices + 1) {
                slices += GenreStat(
                    name = item.name,
                    totalPlays = item.totalPlays,
                    songCount = item.songCount,
                    totalListenedMs = item.totalListenedMs,
                    score = item.score,
                    fraction = (item.score / totalScore).toFloat().coerceIn(0f, 1f),
                    colorArgb = GenreStat.colorAt(slices.size),
                )
            } else {
                otherPlays += item.totalPlays
                otherMs += item.totalListenedMs
                otherScore += item.score
                otherSongs += item.songCount
            }
        }
        if (otherPlays > 0 || otherScore > 0.0) {
            slices += GenreStat(
                name = "Other",
                totalPlays = otherPlays,
                songCount = otherSongs,
                totalListenedMs = otherMs,
                score = otherScore,
                fraction = (otherScore / totalScore).toFloat().coerceIn(0f, 1f),
                colorArgb = GenreStat.OTHER_COLOR_ARGB,
            )
        }

        val groupList = slices.mapIndexed { idx, g ->
            GroupListenStat(
                name = g.name,
                totalPlays = g.totalPlays,
                totalListenedMs = g.totalListenedMs,
                score = g.score,
                share = g.fraction,
                rank = idx + 1,
                songCount = g.songCount,
                colorArgb = g.colorArgb,
            )
        }
        return groupList to slices
    }

    private fun computeStreaks(days: Set<LocalDate>, today: LocalDate): StreakInfo {
        if (days.isEmpty()) return StreakInfo(0, 0)
        val sorted = days.sorted()
        var longest = 1
        var run = 1
        for (i in 1 until sorted.size) {
            if (sorted[i] == sorted[i - 1].plusDays(1)) {
                run++
                if (run > longest) longest = run
            } else {
                run = 1
            }
        }
        // Current streak stays alive if today OR yesterday has a play
        var current = 0
        var cursor = if (today in days) today else today.minusDays(1)
        while (cursor in days) {
            current++
            cursor = cursor.minusDays(1)
        }
        return StreakInfo(currentDays = current, longestDays = longest)
    }
}
