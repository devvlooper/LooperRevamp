package com.looper.music.features.online

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.min

/**
 * Synthesizes personalized YouTube Music shelves for unauthenticated Guest Mode users
 * using the 4-tier cold-start ladder:
 * - Tier 0: `OnlineApi.home` (or global charts fallback)
 * - Tier 1: 1 radio + 1 artist shelf
 * - Tier 2: quick picks + artist + genre
 * - Tier 3: 6 personalized shelves (quick picks, radio, because, similar, more from, trending)
 */
@Singleton
class GuestFeedService @Inject constructor(
    private val engine: GuestTasteEngine,
    private val onlineApi: OnlineApi,
    private val resolver: OfflineOnlineResolver,
    private val notInterestedStore: NotInterestedStore,
) {
    suspend fun buildGuestFeed(
        profile: GuestTasteProfile? = null,
        force: Boolean = false,
    ): List<OnlineShelf> {
        notInterestedStore.load()
        val taste = profile ?: engine.computeProfile()

        val rawShelves = when (taste.coldStartLevel) {
            0 -> buildLevel0ExploreFeed(force = force)
            1 -> buildLevel1SeedlingFeed(taste)
            2 -> buildLevel2GrowingFeed(taste)
            else -> buildLevel3ThrivingFeed(taste)
        }
        return filterAndEnforceExploration(rawShelves)
    }

    private suspend fun buildLevel0ExploreFeed(force: Boolean): List<OnlineShelf> {
        runCatching {
            val (shelves, _, _) = onlineApi.home(pages = 2, automatic = !force)
            if (shelves.isNotEmpty()) return shelves
        }
        return buildGenreShelf("Top Global Music Charts", "top music charts", null)
    }

    private suspend fun buildLevel1SeedlingFeed(taste: GuestTasteProfile): List<OnlineShelf> {
        val shelves = mutableListOf<OnlineShelf>()
        val resolvedSongs = resolver.resolveSeeds(taste.topSongs.take(3), maxConcurrent = 3)

        val firstSeed = resolvedSongs.firstOrNull { it.videoId != null }
        if (firstSeed != null) {
            val radioTracks = safeSongs { onlineApi.radio(firstSeed.videoId!!, automatic = true) }
            if (radioTracks.isNotEmpty()) {
                shelves += OnlineShelf(
                    title = "Radio: based on ${firstSeed.title}",
                    songs = radioTracks,
                    moreBrowseId = "RDAMVM${firstSeed.videoId}",
                    shelfType = OnlineShelfType.HERO_SPOTLIGHT,
                    kind = ShelfKind.GUEST_RADIO,
                    args = listOf(firstSeed.title),
                )
            }
        }

        if (taste.topArtists.isNotEmpty()) {
            val artistName = taste.topArtists.first().artist
            val artistSongs = safeSongs { searchSongs("$artistName songs") }
            if (artistSongs.isNotEmpty()) {
                shelves += OnlineShelf(
                    title = "Because you listen to $artistName",
                    songs = artistSongs,
                    shelfType = OnlineShelfType.STANDARD_CARDS,
                    kind = ShelfKind.GUEST_BECAUSE,
                    args = listOf(artistName),
                )
            }
        }
        return shelves
    }

    private suspend fun buildLevel2GrowingFeed(taste: GuestTasteProfile): List<OnlineShelf> = coroutineScope {
        val shelves = mutableListOf<OnlineShelf>()
        val topArtist = taste.topArtists.firstOrNull()?.artist

        val resolvedSongsDef = async { resolver.resolveSeeds(taste.topSongs.take(3), maxConcurrent = 3) }
        val artistBrowseDef = async {
            if (!topArtist.isNullOrBlank()) resolver.resolveArtistBrowseId(topArtist) else null
        }

        val resolvedSongs = resolvedSongsDef.await()
        val artistBrowseId = artistBrowseDef.await()

        if (resolvedSongs.isNotEmpty()) {
            buildQuickPicksShelf(resolvedSongs)?.let { shelves += it }
        }
        if (!topArtist.isNullOrBlank()) {
            val (artistShelf, _) = fetchArtistShelves(topArtist, artistBrowseId)
            if (artistShelf != null) shelves += artistShelf
        }
        buildContextualGenreShelf(taste)?.let { shelves += it }
        shelves
    }

    private suspend fun buildLevel3ThrivingFeed(taste: GuestTasteProfile): List<OnlineShelf> = coroutineScope {
        val shelves = mutableListOf<OnlineShelf>()
        val topArtistName = taste.topArtists.firstOrNull()?.artist

        val resolvedSongsDef = async { resolver.resolveSeeds(taste.topSongs.take(5), maxConcurrent = 3) }
        val artistBrowseDef = async {
            if (!topArtistName.isNullOrBlank()) resolver.resolveArtistBrowseId(topArtistName) else null
        }

        val resolvedSongs = resolvedSongsDef.await()
        val artistBrowseId = artistBrowseDef.await()
        val validSeeds = resolvedSongs.filter { it.videoId != null }

        val seed1Radio = if (validSeeds.isNotEmpty()) {
            safeSongs { onlineApi.radio(validSeeds.first().videoId!!, automatic = true) }
        } else {
            emptyList()
        }

        val quickPickSeeds = validSeeds.drop(1).take(3)
        if (quickPickSeeds.isNotEmpty()) {
            buildQuickPicksShelf(quickPickSeeds)?.let { shelves += it }
        } else if (seed1Radio.size > 5) {
            shelves += OnlineShelf(
                title = "Quick picks from your library",
                songs = seed1Radio.drop(1).take(16),
                shelfType = OnlineShelfType.MULTI_ROW_TRACKS,
                kind = ShelfKind.GUEST_QUICK_PICKS,
            )
        }

        if (validSeeds.isNotEmpty() && seed1Radio.isNotEmpty()) {
            val seed1 = validSeeds.first()
            shelves += OnlineShelf(
                title = "Radio: based on ${seed1.title}",
                songs = seed1Radio,
                moreBrowseId = "RDAMVM${seed1.videoId}",
                shelfType = OnlineShelfType.HERO_SPOTLIGHT,
                kind = ShelfKind.GUEST_RADIO,
                args = listOf(seed1.title),
            )
        }

        if (!topArtistName.isNullOrBlank()) {
            val (becauseShelf, similarShelf) = fetchArtistShelves(topArtistName, artistBrowseId)
            if (becauseShelf != null) shelves += becauseShelf
            if (similarShelf != null) shelves += similarShelf
        }

        if (taste.topArtists.size > 1) {
            val artist2 = taste.topArtists[1].artist
            val songs = safeSongs { searchSongs("$artist2 songs") }
            if (songs.isNotEmpty()) {
                shelves += OnlineShelf(
                    title = "More from $artist2",
                    songs = songs.take(15),
                    shelfType = OnlineShelfType.STANDARD_CARDS,
                    kind = ShelfKind.GUEST_MORE_FROM,
                    args = listOf(artist2),
                )
            }
        }

        buildContextualGenreShelf(taste)?.let { shelves += it }
        shelves
    }

    private suspend fun fetchArtistShelves(
        artistName: String,
        browseId: String?,
    ): Pair<OnlineShelf?, OnlineShelf?> {
        var becauseShelf: OnlineShelf? = null
        var similarShelf: OnlineShelf? = null

        runCatching {
            if (!browseId.isNullOrEmpty()) {
                val page = onlineApi.page(browseId)
                if (page.songs.isNotEmpty()) {
                    becauseShelf = OnlineShelf(
                        title = "Because you listen to $artistName",
                        songs = page.songs,
                        moreBrowseId = browseId,
                        shelfType = OnlineShelfType.STANDARD_CARDS,
                        kind = ShelfKind.GUEST_BECAUSE,
                        args = listOf(artistName),
                    )
                }
                for (shelf in page.shelves) {
                    val isArtistShelf = shelf.collections.isNotEmpty() &&
                        shelf.collections.all { it.kind == CollectionKind.ARTIST }
                    if (isArtistShelf || shelf.title.contains("similar", ignoreCase = true)) {
                        similarShelf = OnlineShelf(
                            title = "Similar to $artistName",
                            collections = shelf.collections,
                            shelfType = OnlineShelfType.ARTIST_CIRCLES,
                            kind = ShelfKind.GUEST_SIMILAR,
                            args = listOf(artistName),
                        )
                        break
                    }
                }
            }

            if (becauseShelf == null) {
                val songs = searchSongs("$artistName songs")
                if (songs.isNotEmpty()) {
                    becauseShelf = OnlineShelf(
                        title = "Because you listen to $artistName",
                        songs = songs,
                        shelfType = OnlineShelfType.STANDARD_CARDS,
                        kind = ShelfKind.GUEST_BECAUSE,
                        args = listOf(artistName),
                    )
                }
            }

            if (similarShelf == null) {
                val collections = onlineApi.searchCollections(artistName, CollectionKind.ARTIST, automatic = true)
                val artists = collections.filter {
                    it.kind == CollectionKind.ARTIST &&
                        !it.title.contains(artistName, ignoreCase = true)
                }.take(8)
                if (artists.isNotEmpty()) {
                    similarShelf = OnlineShelf(
                        title = "Similar to $artistName",
                        collections = artists,
                        shelfType = OnlineShelfType.ARTIST_CIRCLES,
                        kind = ShelfKind.GUEST_SIMILAR,
                        args = listOf(artistName),
                    )
                }
            }
        }
        return becauseShelf to similarShelf
    }

    private suspend fun buildContextualGenreShelf(taste: GuestTasteProfile): OnlineShelf? {
        val genre = taste.dominantGenres.firstOrNull()
        if (!genre.isNullOrBlank()) {
            return buildGenreShelf("Trending in $genre", "$genre hits", genre).firstOrNull()
        }
        val scriptQuery = when (taste.primaryLanguageScript) {
            "Devanagari" -> "Hindi hits"
            "Hangul" -> "K-pop hits"
            "Kana/Han" -> "J-pop hits"
            "Arabic" -> "Arabic hits"
            "Cyrillic" -> "Russian hits"
            else -> null
        } ?: return null

        return buildGenreShelf(
            title = "Trending in ${taste.primaryLanguageScript}",
            query = scriptQuery,
            genreArg = taste.primaryLanguageScript,
        ).firstOrNull()
    }

    private suspend fun buildQuickPicksShelf(seeds: List<TasteSeed>): OnlineShelf? = coroutineScope {
        val valid = seeds.filter { it.videoId != null }.take(3)
        if (valid.isEmpty()) return@coroutineScope null
        val radios = valid.map { seed ->
            async { safeSongs { onlineApi.radio(seed.videoId!!, automatic = true) } }
        }.awaitAll()
        val interleaved = interleave(radios, 16)
        if (interleaved.isEmpty()) return@coroutineScope null
        OnlineShelf(
            title = "Quick picks from your library",
            songs = interleaved,
            shelfType = OnlineShelfType.MULTI_ROW_TRACKS,
            kind = ShelfKind.GUEST_QUICK_PICKS,
        )
    }

    private suspend fun buildGenreShelf(
        title: String,
        query: String,
        genreArg: String?,
    ): List<OnlineShelf> {
        val songs = safeSongs { searchSongs(query) }
        if (songs.isEmpty()) return emptyList()
        return listOf(
            OnlineShelf(
                title = title,
                songs = songs.take(15),
                shelfType = OnlineShelfType.STANDARD_CARDS,
                kind = ShelfKind.GUEST_TRENDING,
                args = if (genreArg != null) listOf(genreArg) else emptyList(),
            ),
        )
    }

    fun filterAndEnforceExploration(rawShelves: List<OnlineShelf>): List<OnlineShelf> {
        val seenSongIds = mutableSetOf<String>()
        val filtered = mutableListOf<OnlineShelf>()

        for (shelf in rawShelves) {
            val cleanSongs = shelf.songs.filter { s ->
                s.videoType != VIDEO_TYPE_PODCAST &&
                    !notInterestedStore.isBlocked(s) &&
                    seenSongIds.add(s.videoId)
            }
            val cleanCollections = shelf.collections.filter { c ->
                !notInterestedStore.isArtistBlocked(c.title)
            }
            if (cleanSongs.size + cleanCollections.size >= 4) {
                filtered += shelf.copy(songs = cleanSongs, collections = cleanCollections)
            }
        }

        val capped = filtered.take(6).toMutableList()
        if (capped.size >= 4) {
            val hasExplorationInTop4 = capped.take(4).any {
                it.kind == ShelfKind.GUEST_SIMILAR || it.kind == ShelfKind.GUEST_TRENDING
            }
            if (!hasExplorationInTop4) {
                val exploreIdx = capped.indexOfFirst {
                    it.kind == ShelfKind.GUEST_SIMILAR || it.kind == ShelfKind.GUEST_TRENDING
                }
                if (exploreIdx != -1) {
                    val exploreShelf = capped.removeAt(exploreIdx)
                    capped.add(min(3, capped.size), exploreShelf)
                }
            }
        }
        return capped
    }

    private suspend fun searchSongs(query: String): List<OnlineSong> =
        onlineApi.searchSongs(query, automatic = true).first

    private suspend fun safeSongs(block: suspend () -> List<OnlineSong>): List<OnlineSong> =
        runCatching { block() }.getOrDefault(emptyList())

    private fun interleave(lists: List<List<OnlineSong>>, max: Int): List<OnlineSong> {
        val out = mutableListOf<OnlineSong>()
        val seen = mutableSetOf<String>()
        var i = 0
        while (out.size < max) {
            var any = false
            for (list in lists) {
                if (i < list.size) {
                    any = true
                    if (seen.add(list[i].videoId)) {
                        out += list[i]
                        if (out.size >= max) break
                    }
                }
            }
            if (!any) break
            i++
        }
        return out
    }
}
