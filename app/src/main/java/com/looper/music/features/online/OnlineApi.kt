package com.looper.music.features.online

import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

/**
 * YouTube Music high-level read endpoints (`search`, `get_search_suggestions`,
 * `next`, `browse`, `account/account_menu`, `lyrics`), backed by [InnerTubeClient]
 * and [OnlineParsers].
 */
@Singleton
class OnlineApi @Inject constructor(
    private val innerTube: InnerTubeClient,
) {
    suspend fun searchSongs(
        query: String,
        continuation: String? = null,
        automatic: Boolean = false,
    ): Pair<List<OnlineSong>, String?> {
        val body = if (continuation == null) {
            mapOf("query" to query, "params" to FILTER_SONGS)
        } else {
            mapOf("continuation" to continuation)
        }
        val root = innerTube.music("search", body, automatic = automatic)
        return OnlineParsers.parseSongSearch(root)
    }

    suspend fun searchCollections(
        query: String,
        kind: CollectionKind,
        automatic: Boolean = false,
    ): List<OnlineCollection> =
        searchCollectionsPage(query, kind, automatic = automatic).first

    suspend fun searchCollectionsPage(
        query: String,
        kind: CollectionKind,
        continuation: String? = null,
        automatic: Boolean = false,
    ): Pair<List<OnlineCollection>, String?> {
        val params = when (kind) {
            CollectionKind.ALBUM -> FILTER_ALBUMS
            CollectionKind.ARTIST -> FILTER_ARTISTS
            CollectionKind.PLAYLIST, CollectionKind.CHART, CollectionKind.MOOD -> FILTER_PLAYLISTS
        }
        val body = if (continuation == null) {
            mapOf("query" to query, "params" to params)
        } else {
            mapOf("continuation" to continuation)
        }
        val root = innerTube.music("search", body, automatic = automatic)
        val (cards, token) = OnlineParsers.parseCollectionSearchPage(root)
        return cards.filter { it.kind == kind || (kind == CollectionKind.PLAYLIST && it.kind == CollectionKind.CHART) } to token
    }

    suspend fun suggestions(input: String): List<String> {
        val root = innerTube.music("music/get_search_suggestions", mapOf("input" to input))
        return OnlineParsers.parseSuggestions(root)
    }

    suspend fun richSuggestions(input: String): List<OnlineSuggestion> {
        val root = innerTube.music("music/get_search_suggestions", mapOf("input" to input))
        return OnlineParsers.parseRichSuggestions(root)
    }

    suspend fun radioPlaylist(
        playlistId: String,
        videoId: String? = null,
        automatic: Boolean = false,
    ): List<OnlineSong> {
        val body = buildMap<String, Any?> {
            put("playlistId", playlistId)
            if (videoId != null) put("videoId", videoId)
            put("isAudioOnly", true)
        }
        val rows = OnlineParsers.parseRadio(innerTube.music("next", body, automatic = automatic))
        return if (videoId != null) rows.filter { it.videoId != videoId } else rows
    }

    suspend fun radio(
        videoId: String,
        automatic: Boolean = false,
    ): List<OnlineSong> =
        radioPlaylist("RDAMVM$videoId", videoId = videoId, automatic = automatic)

    /**
     * Returns the music video counterpart `videoId` for an audio track via InnerTube `next`
     * (Song/Video toggle), or `null` when none exists.
     */
    suspend fun videoCounterpart(videoId: String): String? =
        videoCounterpart(videoId, automatic = true)

    suspend fun videoCounterpart(
        videoId: String,
        automatic: Boolean = true,
    ): String? = runCatching {
        val root = innerTube.music("next", mapOf("videoId" to videoId), automatic = automatic)
        OnlineParsers.parseCounterpart(root, videoId)
    }.getOrNull()

    suspend fun details(videoId: String): OnlineSong? = runCatching {
        val root = innerTube.music("next", mapOf("videoId" to videoId, "isAudioOnly" to true))
        OnlineParsers.parseSongDetails(root, videoId)
    }.getOrNull()

    suspend fun home(
        params: String? = null,
        pages: Int = 2,
        automatic: Boolean = false,
    ): Triple<List<OnlineShelf>, List<OnlineMood>, String?> {
        val firstBody = buildMap<String, Any?> {
            put("browseId", "FEmusic_home")
            if (params != null) put("params", params)
        }
        val first = innerTube.music("browse", firstBody, automatic = automatic)
        val shelves = OnlineParsers.parseShelves(first).toMutableList()
        var token = OnlineParsers.homeContinuation(first)

        for (i in 1 until pages) {
            val tok = token ?: break
            val next = withTimeoutOrNull(6_000L) {
                runCatching {
                    innerTube.music("browse", mapOf("continuation" to tok), automatic = automatic)
                }.getOrNull()
            } ?: break
            shelves += OnlineParsers.parseShelves(next)
            token = OnlineParsers.homeContinuation(next)
        }
        return Triple(shelves, OnlineParsers.parseMoods(first), token)
    }

    suspend fun homeMore(
        continuation: String,
        automatic: Boolean = false,
    ): Pair<List<OnlineShelf>, String?> {
        val root = innerTube.music("browse", mapOf("continuation" to continuation), automatic = automatic)
        return OnlineParsers.parseShelves(root) to OnlineParsers.homeContinuation(root)
    }

    suspend fun listItems(
        browseId: String,
        title: String,
        params: String? = null,
        pages: Int = 1,
        automatic: Boolean = false,
    ): OnlineShelf {
        val initialBody = buildMap<String, Any?> {
            put("browseId", browseId)
            if (params != null) put("params", params)
        }
        var json = innerTube.music("browse", initialBody, automatic = automatic)
        val songs = mutableListOf<OnlineSong>()
        val cards = mutableListOf<OnlineCollection>()
        val seen = mutableSetOf<String>()

        val limitPages = pages.coerceIn(1, MAX_PAGES)
        for (i in 0 until limitPages) {
            val page = OnlineParsers.parseListItems(json, title)
            val before = seen.size
            songs += page.songs.filter { seen.add(it.videoId) }
            cards += page.collections.filter { seen.add(it.browseId) }
            val token = OnlineParsers.listContinuation(json)
            if (token == null || i + 1 >= limitPages || seen.size == before) break
            delay(800L)
            json = runCatching {
                innerTube.music("browse", mapOf("continuation" to token), automatic = automatic)
            }.getOrNull() ?: break
        }

        return OnlineShelf(
            title = title,
            songs = songs,
            collections = cards,
            moreBrowseId = browseId,
            moreParams = params,
        )
    }

    suspend fun listPage(
        browseId: String?,
        title: String,
        params: String? = null,
        continuation: String? = null,
        automatic: Boolean = false,
    ): Pair<OnlineShelf, String?> {
        val body = if (continuation != null) {
            mapOf("continuation" to continuation)
        } else {
            buildMap {
                if (browseId != null) put("browseId", browseId)
                if (params != null) put("params", params)
            }
        }
        val json = innerTube.music("browse", body, automatic = automatic)
        return OnlineParsers.parseListItems(json, title) to OnlineParsers.listContinuation(json)
    }

    suspend fun page(
        browseId: String,
        automatic: Boolean = false,
    ): OnlinePage {
        val page = OnlineParsers.parsePage(
            innerTube.music("browse", mapOf("browseId" to browseId), automatic = automatic),
        )
        if (browseId.startsWith("UC")) {
            val moreBrowseId = page.moreSongsBrowseId
            if (moreBrowseId != null) {
                runCatching {
                    val moreShelf = listItems(
                        browseId = moreBrowseId,
                        title = page.title,
                        params = page.moreSongsParams,
                        pages = MAX_PAGES,
                        automatic = true,
                    )
                    if (moreShelf.songs.isNotEmpty()) {
                        val seen = page.songs.map { it.videoId }.toMutableSet()
                        val allSongs = page.songs + moreShelf.songs.filter { seen.add(it.videoId) }
                        return page.copy(songs = allSongs)
                    }
                }
            }
            return page
        }

        var token = page.continuation ?: return page
        val songs = page.songs.toMutableList()
        val seen = songs.map { it.videoId }.toMutableSet()
        for (i in 0 until MAX_PAGES) {
            val nextJson = runCatching {
                innerTube.music("browse", mapOf("continuation" to token), automatic = automatic)
            }.getOrNull() ?: break
            val (more, nextToken) = OnlineParsers.parsePageContinuation(nextJson, thumbFallback = page.thumbnail)
            val fresh = more.filter { seen.add(it.videoId) }
            if (fresh.isEmpty() || nextToken == null || nextToken == token) break
            songs += fresh
            token = nextToken
        }
        return page.copy(songs = songs, continuation = null)
    }

    suspend fun account(): Pair<String?, String?> {
        val json = innerTube.music("account/account_menu", emptyMap())
        return OnlineParsers.parseAccountName(json) to OnlineParsers.parseAccountPhoto(json)
    }

    suspend fun lyrics(videoId: String): String? {
        val next = innerTube.music(
            "next",
            mapOf("videoId" to videoId, "isAudioOnly" to true),
            automatic = true,
        )
        val browseId = OnlineParsers.parseLyricsBrowseId(next) ?: return null
        val browse = innerTube.music("browse", mapOf("browseId" to browseId), automatic = true)
        return OnlineParsers.parseLyrics(browse)
    }

    companion object {
        private const val FILTER_SONGS = "EgWKAQIIAWoKEAkQBRAKEAMQBA%3D%3D"
        private const val FILTER_ALBUMS = "EgWKAQIYAWoKEAkQAxAEEAkQBQ%3D%3D"
        private const val FILTER_ARTISTS = "EgWKAQIgAWoKEAkQChAFEAMQBA%3D%3D"
        private const val FILTER_PLAYLISTS = "EgeKAQQoADgBagwQDhAKEAMQBRAJEAQ%3D"
        private const val MAX_PAGES = 50
    }
}
