package com.looper.music.features.online

import com.looper.music.data.db.SongEntity
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.math.roundToInt

const val VIDEO_TYPE_ALBUM = "MUSIC_VIDEO_TYPE_ATV"
const val VIDEO_TYPE_OMV = "MUSIC_VIDEO_TYPE_OMV"
const val VIDEO_TYPE_FAN_UPLOAD = "MUSIC_VIDEO_TYPE_UGC"
const val VIDEO_TYPE_PODCAST = "MUSIC_VIDEO_TYPE_PODCAST_EPISODE"

enum class CollectionKind {
    ALBUM,
    ARTIST,
    PLAYLIST,
    CHART,
    MOOD,
}

enum class MixKind {
    SONG_RADIO,
    PLAYLIST_RADIO,
    ARTIST_RADIO,
    ARTIST_SHUFFLE,
    PERSONAL_MIX,
    EDITORIAL_PLAYLIST,
}

enum class ShelfKind {
    REGULAR,
    DISCOVER,
    GUEST_QUICK_PICKS,
    GUEST_RADIO,
    GUEST_BECAUSE,
    GUEST_SIMILAR,
    GUEST_MORE_FROM,
    GUEST_TRENDING,
}

enum class OnlineShelfType {
    HERO_SPOTLIGHT,
    MULTI_ROW_TRACKS,
    STANDARD_CARDS,
    GENRE_GRID,
    ARTIST_CIRCLES,
    SPEED_DIAL,
    VIDEO_CARDS,
    DISCOVER_CARDS,
    FEATURED_RELEASE,
    PLAYLIST_PREVIEW,
    MIX_CARDS,
}

@Serializable
data class OnlineSong(
    val videoId: String,
    val title: String,
    val artist: String? = null,
    val album: String? = null,
    val durationMs: Int? = null,
    val thumbnail: String? = null,
    val videoType: String? = null,
    val year: Int? = null,
    val setVideoId: String? = null,
    val feedbackToken: String? = null,
    val likeStatus: String? = null,
) {
    val isAlbumAudio: Boolean
        get() = videoType == VIDEO_TYPE_ALBUM

    val path: String
        get() = "yt:$videoId"

    fun toSongEntity(): SongEntity = SongEntity(
        path = path,
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs?.toLong(),
        artPath = thumbnail,
        year = year,
        dateAdded = System.currentTimeMillis(),
    )

    fun toOnlineTrack(): OnlineTrack = OnlineTrack(
        videoId = videoId,
        title = title,
        artist = artist ?: "YouTube Music",
        album = album,
        durationText = durationMs?.let(::formatDurationMs),
        durationSeconds = ((durationMs ?: 0) / 1000.0).roundToInt(),
        thumbnailUrl = thumbnail,
    )

    companion object {
        private fun formatDurationMs(ms: Int): String {
            val totalSec = (ms / 1000).coerceAtLeast(0)
            val m = totalSec / 60
            val s = totalSec % 60
            return "$m:${s.toString().padStart(2, '0')}"
        }
    }
}

@Serializable
data class OnlineCollection(
    val browseId: String,
    val title: String,
    val kind: CollectionKind,
    val subtitle: String? = null,
    val thumbnail: String? = null,
    val mixKind: MixKind? = null,
    val artists: List<String> = emptyList(),
    val isRadio: Boolean = mixKind != null && mixKind != MixKind.EDITORIAL_PLAYLIST,
    val isOwned: Boolean = false,
    val playlistId: String? = null,
)

@Serializable
data class OnlineShelf(
    val title: String,
    val songs: List<OnlineSong> = emptyList(),
    val collections: List<OnlineCollection> = emptyList(),
    val moreBrowseId: String? = null,
    val moreParams: String? = null,
    val shelfType: OnlineShelfType? = null,
    val kind: ShelfKind = ShelfKind.REGULAR,
    val args: List<String> = emptyList(),
    val renderer: String? = null,
    val itemsPerColumn: Int? = null,
) {
    val type: OnlineShelfType
        get() = shelfType ?: OnlineParsers.classifyShelf(this)

    val isEmpty: Boolean
        get() = songs.isEmpty() && collections.isEmpty()

    /** Backwards-compatible accessor matching the previous `OnlineShelf(title, tracks)` model. */
    val tracks: List<OnlineTrack>
        get() = songs.map { it.toOnlineTrack() }
}

@Serializable
data class OnlineMood(
    val title: String,
    val params: String,
)

@Serializable
data class OnlineSuggestion(
    val text: String,
    val isHistory: Boolean = false,
    val feedbackToken: String? = null,
    val song: OnlineSong? = null,
    val collection: OnlineCollection? = null,
)

data class OnlinePage(
    val title: String,
    val subtitle: String? = null,
    val thumbnail: String? = null,
    val songs: List<OnlineSong> = emptyList(),
    val shelves: List<OnlineShelf> = emptyList(),
    val continuation: String? = null,
    val moreSongsBrowseId: String? = null,
    val moreSongsParams: String? = null,
    val playlistId: String? = null,
    val channelId: String? = null,
    val isSubscribed: Boolean? = null,
    val isSaved: Boolean? = null,
    val isOwned: Boolean = false,
)

/**
 * InnerTube (`music.youtube.com`, `WEB_REMIX`) response parsers.
 */
object OnlineParsers {
    private val YEAR_REGEX = Regex("""^(19|20)\d{2}$""")
    private val DURATION_REGEX = Regex("""^(\d+):(\d{2})(?::(\d{2}))?$""")
    private val GOOGLE_SIZE_REGEX = Regex("""=w\d+-h\d+""")

    fun mixKindFromId(browseId: String?): MixKind? {
        if (browseId == null) return null
        val id = if (browseId.startsWith("VL")) browseId.substring(2) else browseId
        return when {
            id.startsWith("RDAMVM") -> MixKind.SONG_RADIO
            id.startsWith("RDAMPL") -> MixKind.PLAYLIST_RADIO
            id.startsWith("RDEM") -> MixKind.ARTIST_RADIO
            id.startsWith("RDAO") -> MixKind.ARTIST_SHUFFLE
            id.startsWith("RDTMAK") -> MixKind.PERSONAL_MIX
            id.startsWith("RDCLAK") -> MixKind.EDITORIAL_PLAYLIST
            else -> null
        }
    }

    fun isRadioStation(browseId: String?, @Suppress("UNUSED_PARAMETER") title: String? = null): Boolean {
        val kind = mixKindFromId(browseId)
        return kind != null && kind != MixKind.EDITORIAL_PLAYLIST
    }

    fun classifyShelf(shelf: OnlineShelf): OnlineShelfType {
        shelf.shelfType?.let { return it }

        if (shelf.collections.isNotEmpty() && shelf.collections.all { it.kind == CollectionKind.ARTIST }) {
            return OnlineShelfType.ARTIST_CIRCLES
        }

        if (shelf.renderer == "musicNavigationButtonRenderer" ||
            (shelf.collections.isNotEmpty() && shelf.collections.all {
                it.kind == CollectionKind.MOOD ||
                    it.browseId.startsWith("FEmusic_moods_and_genres") ||
                    it.browseId.startsWith("FEmusic_genre") ||
                    it.browseId.startsWith("FEmusic_workout") ||
                    it.browseId.startsWith("FEmusic_focus") ||
                    it.browseId.startsWith("FEmusic_party")
            })
        ) {
            return OnlineShelfType.GENRE_GRID
        }

        if (shelf.renderer == "musicResponsiveListItemRenderer" ||
            (shelf.songs.isNotEmpty() && shelf.collections.isEmpty())
        ) {
            return OnlineShelfType.MULTI_ROW_TRACKS
        }

        if (shelf.renderer == "musicImmersiveCarouselShelfRenderer") {
            return OnlineShelfType.HERO_SPOTLIGHT
        }

        if (shelf.collections.isNotEmpty()) {
            val stationCount = shelf.collections.count { it.isRadio }
            if (stationCount.toDouble() / shelf.collections.size >= 0.6) {
                return OnlineShelfType.HERO_SPOTLIGHT
            }
        }

        return OnlineShelfType.STANDARD_CARDS
    }

    fun cleanMixTitle(raw: String): String {
        var t = raw.trim()
        val lower = t.lowercase()
        t = when {
            lower.startsWith("mix - ") -> t.substring(6).trim()
            lower.startsWith("mix: ") -> t.substring(5).trim()
            lower.startsWith("radio: ") -> t.substring(7).trim()
            lower.endsWith(" mix") -> t.substring(0, t.length - 4).trim()
            lower.endsWith(" radio") -> t.substring(0, t.length - 6).trim()
            else -> t
        }
        return t.ifEmpty { raw.trim() }
    }

    fun mixTitle(c: OnlineCollection): String =
        if (c.mixKind == null || c.mixKind == MixKind.EDITORIAL_PLAYLIST) c.title else cleanMixTitle(c.title)

    fun cleanMixSubtitle(
        rawTitle: String,
        rawSubtitle: String?,
        browseId: String? = null,
        artists: List<String> = emptyList(),
    ): String? {
        val cleanT = cleanMixTitle(rawTitle).lowercase()
        fun norm(s: String): String = s
            .lowercase()
            .replace(Regex("""\b(mix|radio)\b""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""[\s•\-]+"""), " ")
            .trim()

        val normT = norm(cleanT)
        val normS = rawSubtitle?.let(::norm).orEmpty()
        if (normS.isNotEmpty() && normS != normT) {
            var sub = rawSubtitle!!.trim()
            if (sub.startsWith("Mix • ")) sub = sub.substring(6).trim()
            if (sub.startsWith("Mix - ")) sub = sub.substring(6).trim()
            if (sub.startsWith("Radio • ")) sub = sub.substring(8).trim()
            return sub
        }

        if (artists.isNotEmpty()) return artists.take(3).joinToString(", ")

        return when (mixKindFromId(browseId)) {
            MixKind.SONG_RADIO -> "Endless Radio • Based on track"
            MixKind.ARTIST_RADIO, MixKind.ARTIST_SHUFFLE -> "Artist Station • Complete catalog & similar"
            MixKind.PERSONAL_MIX -> "Made for you"
            MixKind.EDITORIAL_PLAYLIST -> "Curated Blend • Dynamic flow"
            MixKind.PLAYLIST_RADIO -> "Endless Radio • Based on playlist"
            null -> null
        }
    }

    fun applyFeedLayoutPass(shelves: List<OnlineShelf>): List<OnlineShelf> {
        val typed = mutableListOf<OnlineShelf>()
        var heroCount = 0
        var trackListCount = 0
        var songStyleIndex = 0
        var cardShelfCount = 0
        var previous: OnlineShelfType? = null

        for (shelf in shelves) {
            val base = shelf.type
            val cs = shelf.collections
            val options: List<OnlineShelfType> = when {
                base == OnlineShelfType.HERO_SPOTLIGHT -> buildList {
                    if (heroCount < 2) add(OnlineShelfType.HERO_SPOTLIGHT)
                    add(OnlineShelfType.STANDARD_CARDS)
                }
                base == OnlineShelfType.MULTI_ROW_TRACKS && shelf.songs.isNotEmpty() -> {
                    val rotating = buildList {
                        if (isVideoShelf(shelf)) add(OnlineShelfType.VIDEO_CARDS)
                        if (shelf.songs.size >= 9) add(OnlineShelfType.SPEED_DIAL)
                        add(OnlineShelfType.DISCOVER_CARDS)
                    }
                    val start = songStyleIndex++ % rotating.size
                    buildList {
                        if (trackListCount < 2) add(OnlineShelfType.MULTI_ROW_TRACKS)
                        addAll(rotating.drop(start))
                        addAll(rotating.take(start))
                    }
                }
                base == OnlineShelfType.STANDARD_CARDS && cs.isNotEmpty() && shelf.songs.isEmpty() -> {
                    val rich = when {
                        cs.all { it.kind == CollectionKind.ALBUM } -> OnlineShelfType.FEATURED_RELEASE
                        cs.all { it.kind == CollectionKind.PLAYLIST && !it.isRadio } -> OnlineShelfType.PLAYLIST_PREVIEW
                        cs.all { it.isRadio } -> OnlineShelfType.MIX_CARDS
                        else -> null
                    }
                    if (cardShelfCount++ % 2 == 1) {
                        listOfNotNull(rich, OnlineShelfType.STANDARD_CARDS)
                    } else {
                        listOfNotNull(OnlineShelfType.STANDARD_CARDS, rich)
                    }
                }
                else -> listOf(base)
            }
            val chosenType = options.firstOrNull { it != previous } ?: options.first()
            if (chosenType == OnlineShelfType.HERO_SPOTLIGHT) heroCount++
            if (chosenType == OnlineShelfType.MULTI_ROW_TRACKS) trackListCount++
            previous = chosenType
            typed += if (chosenType == base) shelf else shelf.copy(shelfType = chosenType)
        }
        return spreadStyles(typed)
    }

    private fun spreadStyles(shelves: List<OnlineShelf>): List<OnlineShelf> {
        val rest = shelves.toMutableList()
        val out = mutableListOf<OnlineShelf>()
        while (rest.isNotEmpty()) {
            val idx = rest.indexOfFirst { out.isEmpty() || it.type != out.last().type }
            out += rest.removeAt(if (idx < 0) 0 else idx)
        }
        return out
    }

    private fun isVideoShelf(shelf: OnlineShelf): Boolean {
        val videos = shelf.songs.count { it.videoType != null && it.videoType != VIDEO_TYPE_ALBUM }
        return videos * 2 > shelf.songs.size
    }

    fun deduplicateShelves(shelves: List<OnlineShelf>): List<OnlineShelf> {
        val seenBrowseIds = mutableSetOf<String>()
        val seenSongIds = mutableSetOf<String>()
        val result = mutableListOf<OnlineShelf>()
        for (shelf in shelves) {
            val dedupedCollections = shelf.collections.filter { seenBrowseIds.add(it.browseId) }
            val dedupedSongs = shelf.songs.filter { seenSongIds.add(it.videoId) }
            if (dedupedCollections.size + dedupedSongs.size >= 3) {
                result += shelf.copy(collections = dedupedCollections, songs = dedupedSongs)
            }
        }
        return result
    }

    // ------------------------------------------------------------ JSON helpers

    fun findAll(node: JsonElement?, key: String): List<JsonObject> {
        val out = mutableListOf<JsonObject>()
        fun walk(n: JsonElement?) {
            when (n) {
                is JsonObject -> {
                    for ((k, v) in n) {
                        if (k == key && v is JsonObject) out += v
                        walk(v)
                    }
                }
                is JsonArray -> n.forEach(::walk)
                else -> Unit
            }
        }
        walk(node)
        return out
    }

    private fun at(node: JsonElement?, vararg path: Any): JsonElement? {
        var cur = node
        for (p in path) {
            cur = when {
                p is String && cur is JsonObject -> cur[p]
                p is Int && cur is JsonArray && p in 0 until cur.size -> cur[p]
                else -> return null
            }
        }
        return cur
    }

    private fun JsonElement?.asStr(): String? = (this as? JsonPrimitive)?.contentOrNull

    private fun runs(text: JsonElement?): List<JsonObject> =
        (at(text, "runs") as? JsonArray)?.mapNotNull { it as? JsonObject } ?: emptyList()

    fun runText(text: JsonElement?): String? {
        val simple = at(text, "simpleText").asStr()
        if (!simple.isNullOrEmpty()) return simple
        val joined = runs(text).joinToString("") { it["text"].asStr().orEmpty() }
        return joined.ifEmpty { null }
    }

    private fun pageType(run: JsonObject): String? =
        at(
            run,
            "navigationEndpoint",
            "browseEndpoint",
            "browseEndpointContextSupportedConfigs",
            "browseEndpointContextMusicConfig",
            "pageType",
        ).asStr()

    private fun browseId(run: JsonObject): String? =
        at(run, "navigationEndpoint", "browseEndpoint", "browseId").asStr()

    private fun isArtistRun(r: JsonObject): Boolean {
        val type = pageType(r)
        if (type != null) {
            return type == "MUSIC_PAGE_TYPE_ARTIST" || type == "MUSIC_PAGE_TYPE_USER_CHANNEL"
        }
        return browseId(r)?.startsWith("UC") == true
    }

    private fun isAlbumRun(r: JsonObject): Boolean {
        val type = pageType(r)
        if (type != null) return type == "MUSIC_PAGE_TYPE_ALBUM"
        return browseId(r)?.startsWith("MPRE") == true
    }

    private fun videoType(r: JsonObject): String? {
        val own = at(
            r,
            "navigationEndpoint",
            "watchEndpoint",
            "watchEndpointMusicSupportedConfigs",
            "watchEndpointMusicConfig",
            "musicVideoType",
        ).asStr()
        if (own != null) return own
        for (area in listOf(r["overlay"], r["flexColumns"])) {
            val found = findAll(area, "watchEndpointMusicConfig").firstOrNull()?.get("musicVideoType").asStr()
            if (found != null) return found
        }
        return null
    }

    fun parseDuration(text: String?): Int? {
        val m = DURATION_REGEX.matchEntire(text?.trim().orEmpty()) ?: return null
        val a = m.groupValues[1].toIntOrNull() ?: return null
        val b = m.groupValues[2].toIntOrNull() ?: return null
        val c = m.groupValues[3].takeIf { it.isNotEmpty() }?.toIntOrNull()
        val secs = if (c == null) a * 60 + b else a * 3600 + b * 60 + c
        return secs * 1000
    }

    fun bestThumbnail(node: JsonElement?): String? {
        if (node == null) return null
        val lists = findAll(JsonObject(mapOf("x" to node)), "thumbnail")
        var thumbs: JsonArray? = null
        for (t in lists) {
            val l = t["thumbnails"] as? JsonArray
            if (l != null && l.isNotEmpty()) {
                thumbs = l
                break
            }
        }
        thumbs = thumbs ?: (at(node, "thumbnails") as? JsonArray)
        if (thumbs == null || thumbs.isEmpty()) return null
        val url = (thumbs.lastOrNull() as? JsonObject)?.get("url").asStr() ?: return null
        val big = url.replaceFirst(GOOGLE_SIZE_REGEX, "=w544-h544")
        return if (big.startsWith("//")) "https:$big" else big
    }

    private fun artistsFrom(runsList: List<JsonObject>): String? {
        val names = runsList.filter(::isArtistRun).mapNotNull { it["text"].asStr() }
        return if (names.isEmpty()) null else names.joinToString(", ")
    }

    private fun extractLikeStatus(node: JsonElement?): String? {
        val likeRenderer = findAll(node, "likeButtonRenderer").firstOrNull()
        likeRenderer?.get("likeStatus").asStr()?.let { return it }
        val toggle = findAll(node, "toggleMenuServiceItemRenderer").firstOrNull {
            val icon = at(it, "defaultIcon", "iconType").asStr()
            icon == "LIKE" || icon == "DISLIKE" || icon == "FAVORITE"
        }
        if (toggle != null) {
            val isToggled = (toggle["isToggled"] as? JsonPrimitive)?.booleanOrNull == true
            if (isToggled) return "LIKE"
        }
        return null
    }

    // ------------------------------------------------------------ items

    fun songFromListItem(
        r: JsonObject,
        albumFallback: String? = null,
        thumbFallback: String? = null,
        artistFallback: String? = null,
    ): OnlineSong? {
        val videoId = at(r, "playlistItemData", "videoId").asStr()
            ?: findAll(r["overlay"], "watchEndpoint").firstOrNull()?.get("videoId").asStr()
            ?: at(r, "navigationEndpoint", "watchEndpoint", "videoId").asStr()
            ?: return null
        val type = videoType(r)
        if (type == VIDEO_TYPE_PODCAST) return null

        val columns = (r["flexColumns"] as? JsonArray)
            ?.map { at(it, "musicResponsiveListItemFlexColumnRenderer", "text") }
            ?: emptyList()
        if (columns.isEmpty()) return null
        val title = runText(columns.firstOrNull()) ?: return null

        val restRuns = columns.drop(1).flatMap { runs(it) }
        val albumRun = restRuns.firstOrNull(::isAlbumRun)

        var duration: Int? = null
        for (c in (r["fixedColumns"] as? JsonArray).orEmpty()) {
            if (duration == null) {
                duration = parseDuration(runText(at(c, "musicResponsiveListItemFixedColumnRenderer", "text")))
            }
        }
        for (run in restRuns) {
            if (duration == null) {
                duration = parseDuration(run["text"].asStr())
            }
        }

        val setVideoId = at(r, "playlistItemData", "playlistSetVideoId").asStr()
            ?: findAll(r["overlay"], "watchEndpoint").firstOrNull()?.get("playlistSetVideoId").asStr()
        val feedbackToken = findAll(r["menu"], "feedbackEndpoint").firstOrNull()?.get("feedbackToken").asStr()
        val likeStatus = extractLikeStatus(r["menu"]) ?: extractLikeStatus(r)

        return OnlineSong(
            videoId = videoId,
            title = title,
            artist = artistsFrom(restRuns) ?: artistFallback,
            album = albumRun?.get("text").asStr() ?: albumFallback,
            durationMs = duration,
            thumbnail = bestThumbnail(r["thumbnail"]) ?: thumbFallback,
            videoType = type,
            setVideoId = setVideoId,
            feedbackToken = feedbackToken,
            likeStatus = likeStatus,
        )
    }

    private fun kindFor(pageType: String?, browseId: String): CollectionKind? {
        when (pageType) {
            "MUSIC_PAGE_TYPE_ALBUM" -> return CollectionKind.ALBUM
            "MUSIC_PAGE_TYPE_PLAYLIST" -> return if (browseId.startsWith("FEmusic_charts") || browseId.startsWith("VLPL")) {
                if (browseId.startsWith("FEmusic_charts")) CollectionKind.CHART else CollectionKind.PLAYLIST
            } else {
                CollectionKind.PLAYLIST
            }
            "MUSIC_PAGE_TYPE_ARTIST", "MUSIC_PAGE_TYPE_USER_CHANNEL" -> return CollectionKind.ARTIST
            "MUSIC_PAGE_TYPE_CHARTS" -> return CollectionKind.CHART
            "MUSIC_PAGE_TYPE_MOODS_AND_GENRES", "MUSIC_PAGE_TYPE_GENRE" -> return CollectionKind.MOOD
        }
        if (pageType != null) return null
        return when {
            browseId.startsWith("MPRE") -> CollectionKind.ALBUM
            browseId.startsWith("VL") -> CollectionKind.PLAYLIST
            browseId.startsWith("UC") -> CollectionKind.ARTIST
            browseId.startsWith("FEmusic_charts") -> CollectionKind.CHART
            browseId.startsWith("FEmusic_moods_and_genres") || browseId.startsWith("FEmusic_genre") -> CollectionKind.MOOD
            else -> null
        }
    }

    private fun collectionFromEndpointHolder(
        endpointHolder: JsonObject?,
        title: String?,
        subtitle: String?,
        thumbNode: JsonElement?,
        artists: List<String> = emptyList(),
    ): OnlineCollection? {
        val browse = at(endpointHolder, "navigationEndpoint", "browseEndpoint") as? JsonObject
        var id = browse?.get("browseId").asStr()
        if (id == null) {
            val watchPlaylist = at(endpointHolder, "navigationEndpoint", "watchPlaylistEndpoint") as? JsonObject
            id = watchPlaylist?.get("playlistId").asStr()
        }
        if (id == null) {
            val watch = at(endpointHolder, "navigationEndpoint", "watchEndpoint") as? JsonObject
            id = watch?.get("playlistId").asStr()
        }
        if (id == null || title == null) return null

        val pageTypeVal = at(
            browse,
            "browseEndpointContextSupportedConfigs",
            "browseEndpointContextMusicConfig",
            "pageType",
        ).asStr()
        val kind = kindFor(pageTypeVal, id)
            ?: if (id.startsWith("RD") || id.startsWith("VL")) CollectionKind.PLAYLIST else null
            ?: return null

        val mk = mixKindFromId(id)
        val owned = findAll(endpointHolder?.get("menu"), "deletePlaylistEndpoint").isNotEmpty() ||
            findAll(endpointHolder?.get("menu"), "playlistEditEndpoint").isNotEmpty()
        val overlayNode = endpointHolder?.get("overlay") ?: endpointHolder?.get("thumbnailOverlay")
        val overlayPlaylistId = findAll(overlayNode, "watchPlaylistEndpoint").firstOrNull()?.get("playlistId").asStr()
            ?: findAll(overlayNode, "watchEndpoint").firstOrNull()?.get("playlistId").asStr()

        return OnlineCollection(
            browseId = id,
            title = title,
            kind = kind,
            subtitle = subtitle,
            thumbnail = bestThumbnail(thumbNode),
            mixKind = mk,
            artists = artists,
            isOwned = owned,
            playlistId = overlayPlaylistId,
        )
    }

    fun collectionFromListItem(r: JsonObject): OnlineCollection? {
        val columns = (r["flexColumns"] as? JsonArray)
            ?.map { runText(at(it, "musicResponsiveListItemFlexColumnRenderer", "text")) }
            ?: emptyList()
        val subtitle = columns.drop(1).filterNotNull().joinToString(" • ").ifEmpty { null }
        return collectionFromEndpointHolder(
            endpointHolder = r,
            title = columns.firstOrNull(),
            subtitle = subtitle,
            thumbNode = r["thumbnail"],
        )
    }

    private fun twoRow(r: JsonObject): Pair<OnlineSong?, OnlineCollection?> {
        val title = runText(r["title"])
        val subtitleRuns = runs(r["subtitle"])
        val subtitle = runText(r["subtitle"])
        val artists = artistsFrom(subtitleRuns)
            ?.split(',')
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?: emptyList()

        val videoId = at(r, "navigationEndpoint", "watchEndpoint", "videoId").asStr()
        val playlistId = at(r, "navigationEndpoint", "watchEndpoint", "playlistId").asStr()
            ?: at(r, "navigationEndpoint", "watchPlaylistEndpoint", "playlistId").asStr()

        if (videoId != null && playlistId == null && title != null) {
            return OnlineSong(
                videoId = videoId,
                title = title,
                artist = artistsFrom(subtitleRuns),
                thumbnail = bestThumbnail(r["thumbnailRenderer"]),
                videoType = videoType(r),
            ) to null
        }
        return null to collectionFromEndpointHolder(
            endpointHolder = r,
            title = title,
            subtitle = subtitle,
            thumbNode = r["thumbnailRenderer"],
            artists = artists,
        )
    }

    // ------------------------------------------------------------ pages & shelves

    private fun shelfOf(
        title: String,
        contents: JsonArray,
        moreBrowseId: String? = null,
        moreParams: String? = null,
        renderer: String? = null,
        itemsPerColumn: Int? = null,
    ): OnlineShelf {
        val songs = mutableListOf<OnlineSong>()
        val cards = mutableListOf<OnlineCollection>()
        for (item in contents) {
            val list = at(item, "musicResponsiveListItemRenderer") as? JsonObject
            val two = at(item, "musicTwoRowItemRenderer") as? JsonObject
            val navBtn = at(item, "musicNavigationButtonRenderer") as? JsonObject
            when {
                list != null -> {
                    val s = songFromListItem(list)
                    if (s != null) {
                        songs += s
                    } else {
                        collectionFromListItem(list)?.let { cards += it }
                    }
                }
                two != null -> {
                    val (s, c) = twoRow(two)
                    if (s != null) songs += s
                    if (c != null) cards += c
                }
                navBtn != null -> {
                    val btnTitle = runText(navBtn["buttonText"])
                    if (btnTitle != null) {
                        val browse = (at(navBtn, "clickCommand", "browseEndpoint")
                            ?: at(navBtn, "navigationEndpoint", "browseEndpoint")) as? JsonObject
                        val bId = browse?.get("browseId").asStr().orEmpty()
                        cards += OnlineCollection(
                            browseId = bId,
                            title = btnTitle,
                            kind = if (bId.startsWith("FEmusic_charts")) CollectionKind.CHART else CollectionKind.MOOD,
                        )
                    }
                }
            }
        }
        return OnlineShelf(
            title = title,
            songs = songs,
            collections = cards,
            moreBrowseId = moreBrowseId,
            moreParams = moreParams,
            renderer = renderer,
            itemsPerColumn = itemsPerColumn,
        )
    }

    private fun carousel(s: JsonObject, rendererName: String): OnlineShelf {
        val header = (at(s, "header", "musicCarouselShelfBasicHeaderRenderer")
            ?: at(s, "header", "musicImmersiveCarouselShelfBasicHeaderRenderer")) as? JsonObject
        val more = at(header, "moreContentButton", "buttonRenderer", "navigationEndpoint", "browseEndpoint") as? JsonObject
        val contents = s["contents"] as? JsonArray ?: JsonArray(emptyList())
        val rawIpc = s["numItemsPerColumn"] as? JsonPrimitive
        val itemsPerColumn = rawIpc?.intOrNull ?: rawIpc?.contentOrNull?.toIntOrNull()

        var itemRenderer: String? = null
        val first = contents.firstOrNull() as? JsonObject
        if (first != null) {
            itemRenderer = when {
                first.containsKey("musicNavigationButtonRenderer") -> "musicNavigationButtonRenderer"
                first.containsKey("musicResponsiveListItemRenderer") -> "musicResponsiveListItemRenderer"
                else -> null
            }
        }
        return shelfOf(
            title = runText(header?.get("title")).orEmpty(),
            contents = contents,
            moreBrowseId = more?.get("browseId").asStr(),
            moreParams = more?.get("params").asStr(),
            renderer = itemRenderer ?: rendererName,
            itemsPerColumn = itemsPerColumn,
        )
    }

    fun parseShelves(json: JsonObject): List<OnlineShelf> {
        val out = mutableListOf<OnlineShelf>()
        fun walk(n: JsonElement?) {
            when (n) {
                is JsonObject -> {
                    for ((k, v) in n) {
                        if ((k == "musicCarouselShelfRenderer" || k == "musicImmersiveCarouselShelfRenderer") && v is JsonObject) {
                            out += carousel(v, k)
                        } else {
                            walk(v)
                        }
                    }
                }
                is JsonArray -> n.forEach(::walk)
                else -> Unit
            }
        }
        walk(json)
        return out.filter { !it.isEmpty && it.title.isNotEmpty() }
    }

    fun parseListItems(json: JsonObject, title: String): OnlineShelf {
        val merged = mutableListOf<JsonElement>()
        for (key in listOf("musicResponsiveListItemRenderer", "musicTwoRowItemRenderer")) {
            for (r in findAll(json, key)) {
                merged += JsonObject(mapOf(key to r))
            }
        }
        return shelfOf(title, JsonArray(merged))
    }

    fun listContinuation(json: JsonObject): String? =
        findAll(json, "continuationCommand").firstOrNull()?.get("token").asStr()
            ?: homeContinuation(json)

    fun parseMoods(json: JsonObject): List<OnlineMood> =
        findAll(json, "chipCloudChipRenderer").mapNotNull { chip ->
            val title = runText(chip["text"]) ?: runText(chip["chipText"]) ?: return@mapNotNull null
            val browse = at(chip, "navigationEndpoint", "browseEndpoint") as? JsonObject ?: return@mapNotNull null
            val params = browse["params"].asStr() ?: return@mapNotNull null
            OnlineMood(title = title, params = params)
        }

    fun homeContinuation(json: JsonObject): String? =
        findAll(json, "nextContinuationData").firstOrNull()?.get("continuation").asStr()

    fun parseSongSearch(json: JsonObject): Pair<List<OnlineSong>, String?> {
        val shelf = (at(json, "continuationContents", "musicShelfContinuation") as? JsonObject)
            ?: findAll(json, "musicShelfRenderer").firstOrNull()
            ?: return emptyList<OnlineSong>() to null
        val songs = (shelf["contents"] as? JsonArray).orEmpty().mapNotNull { c ->
            (at(c, "musicResponsiveListItemRenderer") as? JsonObject)?.let { songFromListItem(it) }
        }
        val token = at(shelf, "continuations", 0, "nextContinuationData", "continuation").asStr()
        return songs to token
    }

    fun parseCollectionSearch(json: JsonObject): List<OnlineCollection> =
        findAll(json, "musicResponsiveListItemRenderer").mapNotNull(::collectionFromListItem)

    fun parseCollectionSearchPage(json: JsonObject): Pair<List<OnlineCollection>, String?> {
        val shelf = (at(json, "continuationContents", "musicShelfContinuation") as? JsonObject)
            ?: findAll(json, "musicShelfRenderer").firstOrNull()
        val token = at(shelf, "continuations", 0, "nextContinuationData", "continuation").asStr()
        return parseCollectionSearch(json) to token
    }

    fun parseRadio(json: JsonObject): List<OnlineSong> =
        findAll(json, "playlistPanelVideoRenderer").mapNotNull { r ->
            panelSong(r)?.takeIf { it.videoType != VIDEO_TYPE_PODCAST }
        }

    fun parseSongDetails(json: JsonObject, videoId: String): OnlineSong? {
        for (r in findAll(json, "playlistPanelVideoRenderer")) {
            if (r["videoId"].asStr() == videoId) return panelSong(r)
        }
        return null
    }

    private fun panelSong(r: JsonObject): OnlineSong? {
        val id = r["videoId"].asStr() ?: return null
        val title = runText(r["title"]) ?: return null
        val byline = runs(r["longBylineText"])
        val cut = byline.indexOfFirst { it["text"].asStr()?.trim() == "•" }
        val credit = if (cut == -1) byline else byline.subList(0, cut)
        val rest = if (cut == -1) emptyList() else byline.subList(cut, byline.size)
        val yearText = rest.mapNotNull { it["text"].asStr()?.trim() }.firstOrNull { YEAR_REGEX.matches(it) }
        val artistName = artistsFrom(credit) ?: credit.joinToString("") { it["text"].asStr().orEmpty() }.ifEmpty { null }
        val albumName = byline.firstOrNull(::isAlbumRun)?.get("text").asStr()
        return OnlineSong(
            videoId = id,
            title = title,
            artist = artistName,
            album = albumName,
            durationMs = parseDuration(runText(r["lengthText"])),
            thumbnail = bestThumbnail(r["thumbnail"]),
            videoType = videoType(r),
            year = yearText?.toIntOrNull(),
        )
    }

    fun parsePage(json: JsonObject): OnlinePage {
        val editableHeader = findAll(json, "musicEditablePlaylistDetailHeaderRenderer").firstOrNull()
        val header = findAll(json, "musicResponsiveHeaderRenderer").firstOrNull()
            ?: findAll(json, "musicImmersiveHeaderRenderer").firstOrNull()
            ?: findAll(json, "musicVisualHeaderRenderer").firstOrNull()
            ?: findAll(json, "musicDetailHeaderRenderer").firstOrNull()
            ?: editableHeader?.get("header")?.let {
                (it as? JsonObject)?.get("musicResponsiveHeaderRenderer") as? JsonObject
                    ?: (it as? JsonObject)?.get("musicDetailHeaderRenderer") as? JsonObject
            }

        val title = runText(header?.get("title")).orEmpty()
        val thumb = bestThumbnail(header?.get("thumbnail"))
        val straplineArtist = runText(header?.get("straplineTextOne"))
        val isAlbum = findAll(json, "musicResponsiveHeaderRenderer").isNotEmpty() &&
            findAll(json, "musicPlaylistShelfRenderer").isEmpty()

        val shelf = findAll(json, "musicPlaylistShelfRenderer").firstOrNull()
            ?: findAll(json, "musicShelfRenderer").firstOrNull()
        val songs = mutableListOf<OnlineSong>()
        var token: String? = null
        for (c in (shelf?.get("contents") as? JsonArray).orEmpty()) {
            (at(c, "musicResponsiveListItemRenderer") as? JsonObject)?.let { r ->
                songFromListItem(
                    r = r,
                    albumFallback = if (isAlbum) title else null,
                    thumbFallback = thumb,
                    artistFallback = straplineArtist,
                )?.let { songs += it }
            }
            if (token == null) {
                token = at(c, "continuationItemRenderer", "continuationEndpoint", "continuationCommand", "token").asStr()
            }
        }
        if (token == null) {
            token = at(shelf, "continuations", 0, "nextContinuationData", "continuation").asStr()
        }

        val bottomBrowse = at(shelf, "bottomEndpoint", "browseEndpoint") as? JsonObject
        val moreSongsBrowseId = bottomBrowse?.get("browseId").asStr()
        val moreSongsParams = bottomBrowse?.get("params").asStr()

        val subBtn = findAll(header, "subscribeButtonRenderer").firstOrNull()
        val bookmarkBtn = findAll(header?.get("buttons"), "toggleButtonRenderer").firstOrNull { b ->
            val def = at(b, "defaultIcon", "iconType").asStr()
            val tog = at(b, "toggledIcon", "iconType").asStr()
            def == "BOOKMARK_BORDER" || tog == "BOOKMARK" || def == "LIBRARY_ADD" || tog == "LIBRARY_SAVED"
        }
        val playlistId = shelf?.get("playlistId").asStr()
            ?: findAll(header, "watchEndpoint").firstOrNull()?.get("playlistId").asStr()
            ?: findAll(header, "watchPlaylistEndpoint").firstOrNull()?.get("playlistId").asStr()
            ?: at(findAll(header, "likeEndpoint").firstOrNull(), "target", "playlistId").asStr()
        val isOwned = editableHeader != null ||
            findAll(json, "deletePlaylistEndpoint").isNotEmpty() ||
            findAll(header?.get("menu"), "playlistEditEndpoint").isNotEmpty()

        return OnlinePage(
            title = title,
            subtitle = runText(header?.get("subtitle"))
                ?: straplineArtist
                ?: runText(header?.get("monthlyListenerCount")),
            thumbnail = thumb,
            songs = songs,
            shelves = parseShelves(json),
            continuation = token,
            moreSongsBrowseId = moreSongsBrowseId,
            moreSongsParams = moreSongsParams,
            playlistId = playlistId,
            channelId = subBtn?.get("channelId").asStr(),
            isSubscribed = (subBtn?.get("subscribed") as? JsonPrimitive)?.booleanOrNull,
            isSaved = (bookmarkBtn?.get("isToggled") as? JsonPrimitive)?.booleanOrNull,
            isOwned = isOwned,
        )
    }

    fun parsePageContinuation(
        json: JsonObject,
        thumbFallback: String? = null,
    ): Pair<List<OnlineSong>, String?> {
        val items = (at(json, "onResponseReceivedActions", 0, "appendContinuationItemsAction", "continuationItems") as? JsonArray)
            ?: (at(json, "continuationContents", "musicPlaylistShelfContinuation", "contents") as? JsonArray)
            ?: JsonArray(emptyList())
        val songs = mutableListOf<OnlineSong>()
        var token: String? = null
        for (c in items) {
            (at(c, "musicResponsiveListItemRenderer") as? JsonObject)?.let { r ->
                songFromListItem(r, thumbFallback = thumbFallback)?.let { songs += it }
            }
            if (token == null) {
                token = at(c, "continuationItemRenderer", "continuationEndpoint", "continuationCommand", "token").asStr()
            }
        }
        if (token == null) {
            token = at(json, "continuationContents", "musicPlaylistShelfContinuation", "continuations", 0, "nextContinuationData", "continuation").asStr()
        }
        return songs to token
    }

    fun parseRichSuggestions(json: JsonObject): List<OnlineSuggestion> {
        val out = mutableListOf<OnlineSuggestion>()
        val seenText = mutableSetOf<String>()

        for (h in findAll(json, "historySuggestionRenderer")) {
            val text = runText(h["suggestion"])?.trim()
            if (text.isNullOrEmpty() || !seenText.add("h:${text.lowercase()}")) continue
            val token = at(h, "serviceEndpoint", "deleteSearchHistoryEndpoint", "feedbackToken").asStr()
                ?: at(h, "serviceEndpoint", "feedbackEndpoint", "feedbackToken").asStr()
            out += OnlineSuggestion(text = text, isHistory = true, feedbackToken = token)
        }

        for (s in findAll(json, "searchSuggestionRenderer")) {
            val text = runText(s["suggestion"])?.trim()
            if (text.isNullOrEmpty() || !seenText.add("q:${text.lowercase()}")) continue
            out += OnlineSuggestion(text = text)
        }

        for (r in findAll(json, "musicResponsiveListItemRenderer")) {
            val song = songFromListItem(r)
            if (song != null) {
                out += OnlineSuggestion(text = song.title, song = song)
                continue
            }
            val col = collectionFromListItem(r)
            if (col != null) {
                out += OnlineSuggestion(text = col.title, collection = col)
            }
        }
        return out
    }

    fun parseSuggestions(json: JsonObject): List<String> =
        parseRichSuggestions(json).filter { it.song == null && it.collection == null }.map { it.text }

    fun parseAccountName(json: JsonObject): String? {
        val header = findAll(json, "activeAccountHeaderRenderer").firstOrNull() ?: return null
        return runText(header["accountName"]).orEmpty()
    }

    fun parseAccountPhoto(json: JsonObject): String? {
        val header = findAll(json, "activeAccountHeaderRenderer").firstOrNull() ?: return null
        return bestThumbnail(header["accountPhoto"])
    }

    fun parseLyricsBrowseId(json: JsonObject): String? {
        for (tab in findAll(json, "tabRenderer")) {
            val id = at(tab, "endpoint", "browseEndpoint", "browseId").asStr()
            if (id != null && id.startsWith("MPLY")) return id
        }
        return null
    }

    fun parseLyrics(json: JsonObject): String? =
        runText(findAll(json, "musicDescriptionShelfRenderer").firstOrNull()?.get("description"))

    fun parseCounterpart(json: JsonElement?, videoId: String): String? {
        fun firstVideoId(node: JsonElement?): String? = when (node) {
            is JsonObject -> {
                val id = node["videoId"].asStr()
                if (id != null && id != videoId) id
                else node.values.firstNotNullOfOrNull(::firstVideoId)
            }
            is JsonArray -> node.firstNotNullOfOrNull(::firstVideoId)
            else -> null
        }

        fun mentions(node: JsonElement?): Boolean = when (node) {
            is JsonObject -> node["videoId"].asStr() == videoId || node.values.any(::mentions)
            is JsonArray -> node.any(::mentions)
            else -> false
        }

        fun search(node: JsonElement?): String? = when (node) {
            is JsonObject -> {
                val counterpart = node["counterpart"]
                if (counterpart != null && (!node.containsKey("primaryRenderer") || mentions(node["primaryRenderer"]))) {
                    firstVideoId(counterpart)
                } else {
                    node.values.firstNotNullOfOrNull(::search)
                }
            }
            is JsonArray -> node.firstNotNullOfOrNull(::search)
            else -> null
        }

        return search(json)
    }
}
