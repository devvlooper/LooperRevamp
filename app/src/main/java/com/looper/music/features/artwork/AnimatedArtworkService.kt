package com.looper.music.features.artwork

import android.content.Context
import android.net.ConnectivityManager
import com.looper.music.core.defaults.AnimatedArtworkMode
import com.looper.music.core.preferences.AppJsonStore
import com.looper.music.data.db.SongEntity
import com.looper.music.data.settings.AppSettingsState
import com.looper.music.data.settings.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.RandomAccessFile
import java.net.URI
import java.net.URLEncoder
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs
import kotlin.math.roundToInt

@Serializable
/**
 * 1:1 port of `AnimatedArtworkSettings` (`animated_artwork_service.dart`).
 */
data class AnimatedArtworkSettings(
    val mode: AnimatedArtworkMode = AnimatedArtworkMode.WifiOnly,
    val showOnNowPlaying: Boolean = true,
    val showOnCollections: Boolean = true,
)

/**
 * 1:1 port of `AnimatedArtworkSettingsNotifier` (`animated_artwork_service.dart`).
 */
@Singleton
class AnimatedArtworkSettingsNotifier @Inject constructor() {
    private val _state = kotlinx.coroutines.flow.MutableStateFlow(AnimatedArtworkSettings())
    val state: kotlinx.coroutines.flow.StateFlow<AnimatedArtworkSettings> = _state

    fun update(next: AnimatedArtworkSettings) {
        _state.value = next
    }
}

/**
 * 1:1 port of `FailedMotionArtwork` (`animated_artwork_service.dart`).
 */
@Singleton
class FailedMotionArtwork @Inject constructor() {
    private val _failed = kotlinx.coroutines.flow.MutableStateFlow<Set<String>>(emptySet())
    val failed: kotlinx.coroutines.flow.StateFlow<Set<String>> = _failed

    fun markFailed(key: String) {
        _failed.value = _failed.value + key
    }

    fun clear() {
        _failed.value = emptySet()
    }
}

data class MotionArtworkResult(
    val squareMp4Url: String? = null,
    val tallMp4Url: String? = null,
    val localSquarePath: String? = null,
    val localTallPath: String? = null,
    val fetchedAtMs: Long = System.currentTimeMillis(),
)

@Serializable
data class AnimatedArtwork(
    val key: String,
    val artist: String? = null,
    val album: String? = null,
    val urlSquare: String? = null,
    val urlTall: String? = null,
    val localPathSquare: String? = null,
    val localPathTall: String? = null,
    val fetchedAt: Long = System.currentTimeMillis(),
    val hasMotion: Boolean = false,
    val urlWide: String? = null,
    val stillUrl: String? = null,
    val logoUrl: String? = null,
    val logoAspect: Double? = null,
) {
    val bestSquareMedia: String?
        get() = localPathSquare?.takeIf { it.isNotBlank() } ?: urlSquare

    val bestTallMedia: String?
        get() = localPathTall?.takeIf { it.isNotBlank() } ?: (urlTall ?: bestSquareMedia)

    val bestWideMedia: String?
        get() = urlWide ?: bestTallMedia

    val isExpired: Boolean
        get() {
            if (!hasMotion && fetchedAt < MISSES_VALID_FROM_MS) return true
            val ttlMs = if (key.startsWith("artist:")) {
                if (hasMotion) 24L * 3_600_000L else 10L * 60_000L
            } else {
                (if (hasMotion) 90L else 2L) * 24L * 3_600_000L
            }
            return System.currentTimeMillis() > fetchedAt + ttlMs
        }

    fun toMotionArtworkResult(): MotionArtworkResult = MotionArtworkResult(
        squareMp4Url = urlSquare,
        tallMp4Url = urlTall,
        localSquarePath = localPathSquare,
        localTallPath = localPathTall,
        fetchedAtMs = fetchedAt,
    )

    companion object {
        private const val MISSES_VALID_FROM_MS = 1_796_108_400_000L // 2026-12-01T07:00:00Z

        fun fromArtistEditorial(
            attrs: JsonObject,
            key: String,
            artist: String?,
            fetchedAt: Long = System.currentTimeMillis(),
        ): AnimatedArtwork? {
            fun pick(obj: JsonObject?, vararg keys: String): JsonObject? {
                if (obj == null) return null
                for (k in keys) {
                    val v = obj[k] as? JsonObject
                    if (v != null) return v
                }
                return null
            }

            fun fillImage(img: JsonObject?): String? {
                val tmpl = img?.get("url")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return null
                val w = (img["width"]?.jsonPrimitive?.doubleOrNull ?: 1080.0).roundToInt()
                val h = (img["height"]?.jsonPrimitive?.doubleOrNull ?: 1080.0).roundToInt()
                return tmpl
                    .replace("{w}", w.toString())
                    .replace("{h}", h.toString())
                    .replace("{c}", "")
                    .replace("{f}", "png")
            }

            val ev = attrs["editorialVideo"] as? JsonObject
            val ea = attrs["editorialArtwork"] as? JsonObject
            val wide = pick(ev, "motionArtistWide16x9", "motionArtistFullscreen16x9", "motionDetailRaw")
            val square = pick(ev, "motionArtistSquare1x1", "motionDetailSquare", "motionSquareVideo1x1")
            val wideUrl = wide?.get("video")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            val squareUrl = square?.get("video")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }

            val logo = pick(ea, "musicContentColorLogoTrimmed", "musicContentLogoTrimmed")
            val lw = logo?.get("width")?.jsonPrimitive?.doubleOrNull
            val lh = logo?.get("height")?.jsonPrimitive?.doubleOrNull
            val logoAspect = if (lw != null && lh != null && lh > 0.0) lw / lh else null
            val logoUrl = fillImage(logo)

            if (wideUrl == null && squareUrl == null && logoUrl == null) return null

            val frame = (square?.get("previewFrame") as? JsonObject)
                ?: (wide?.get("previewFrame") as? JsonObject)
            val banner = pick(ea, "bannerUber", "storeFlowcase", "subscriptionHero", "originalFlowcaseBrick")

            return AnimatedArtwork(
                key = key,
                artist = artist,
                urlSquare = squareUrl,
                urlWide = wideUrl,
                stillUrl = fillImage(frame) ?: fillImage(banner),
                logoUrl = logoUrl,
                logoAspect = logoAspect,
                fetchedAt = fetchedAt,
                hasMotion = true,
            )
        }
    }
}

/**
 * Strict yes/no matching for animated artwork ("A canvas from another song is a bug,
 * while no canvas is fine.") with Latin-1 / Latin Extended-A accent folding and ±4s
 * duration tolerance.
 */
object MediaMatch {
    private val foldMap = mapOf(
        'à' to "a", 'á' to "a", 'â' to "a", 'ã' to "a", 'ä' to "a", 'å' to "a",
        'ā' to "a", 'ă' to "a", 'ą' to "a", 'æ' to "ae", 'ç' to "c", 'ć' to "c",
        'ĉ' to "c", 'ċ' to "c", 'č' to "c", 'ď' to "d", 'đ' to "d", 'ð' to "d",
        'è' to "e", 'é' to "e", 'ê' to "e", 'ë' to "e", 'ē' to "e", 'ĕ' to "e",
        'ė' to "e", 'ę' to "e", 'ě' to "e", 'ĝ' to "g", 'ğ' to "g", 'ġ' to "g",
        'ģ' to "g", 'ĥ' to "h", 'ħ' to "h", 'ì' to "i", 'í' to "i", 'î' to "i",
        'ï' to "i", 'ĩ' to "i", 'ī' to "i", 'ĭ' to "i", 'į' to "i", 'ı' to "i",
        'ĳ' to "ij", 'ĵ' to "j", 'ķ' to "k", 'ĺ' to "l", 'ļ' to "l", 'ľ' to "l",
        'ŀ' to "l", 'ł' to "l", 'ñ' to "n", 'ń' to "n", 'ņ' to "n", 'ň' to "n",
        'ŉ' to "n", 'ò' to "o", 'ó' to "o", 'ô' to "o", 'õ' to "o", 'ö' to "o",
        'ø' to "o", 'ō' to "o", 'ŏ' to "o", 'ő' to "o", 'œ' to "oe", 'ŕ' to "r",
        'ŗ' to "r", 'ř' to "r", 'ś' to "s", 'ŝ' to "s", 'ş' to "s", 'š' to "s",
        'ß' to "ss", 'ţ' to "t", 'ť' to "t", 'ŧ' to "t", 'þ' to "th", 'ù' to "u",
        'ú' to "u", 'û' to "u", 'ü' to "u", 'ũ' to "u", 'ū' to "u", 'ŭ' to "u",
        'ů' to "u", 'ű' to "u", 'ų' to "u", 'ŵ' to "w", 'ý' to "y", 'ÿ' to "y",
        'ŷ' to "y", 'ź' to "z", 'ż' to "z", 'ž' to "z", 'ſ' to "s",
    )

    private val brackets = Regex("""\([^)]*\)|\[[^\]]*]""")
    private val dashTail = Regex("""\s+[-–—]\s+.*$""")
    private val nonAlnum = Regex("""[^\p{L}\p{N}]""")
    private val takeWords = Regex("""\b(live|remix|instrumental|acoustic|karaoke|sped up|slowed|nightcore|8d|demo|inst)\b""")
    private val artistSeparators = Regex("""\s*(?:,|&|\bx\b|feat\.?|ft\.?|featuring|with)\s*""", RegexOption.IGNORE_CASE)
    private val compilationWords = listOf("playlist", "essentials", "dj mix", "greatest hits", "now that's what i call")

    fun foldText(s: String): String {
        val lower = s.lowercase()
        val sb = StringBuilder(lower.length)
        for (ch in lower) {
            sb.append(foldMap[ch] ?: ch)
        }
        return sb.toString()
    }

    fun titleKey(s: String): String =
        foldText(s)
            .replace(brackets, " ")
            .replace(dashTail, "")
            .replace(nonAlnum, "")

    private fun takes(s: String): Set<String> =
        takeWords.findAll(foldText(s)).map { it.groupValues[1] }.toSet()

    fun isOtherTake(candidate: String, wanted: String): Boolean =
        !takes(wanted).containsAll(takes(candidate))

    fun sameSong(candidate: String, wanted: String): Boolean {
        val c = titleKey(candidate)
        return c.isNotEmpty() && c == titleKey(wanted) && !isOtherTake(candidate, wanted)
    }

    fun sameArtist(candidate: String, wanted: String): Boolean {
        val c = titleKey(candidate)
        val w = titleKey(wanted)
        if (c.isEmpty() || w.isEmpty()) return false
        return c.contains(w) || w.contains(c)
    }

    fun closeDuration(
        candidateMs: Long?,
        wantedMs: Long?,
        toleranceMs: Long = 4_000L,
    ): Boolean {
        if (candidateMs == null || wantedMs == null || candidateMs <= 0L || wantedMs <= 0L) return true
        return abs(candidateMs - wantedMs) <= toleranceMs
    }

    fun strictMatch(
        wantArtist: String,
        resultArtist: String,
        wantAlbum: String? = null,
        resultAlbum: String? = null,
        wantTitle: String? = null,
        resultTitle: String? = null,
        wantDurationMs: Long? = null,
        resultDurationMs: Long? = null,
    ): Boolean {
        if (!sameArtist(resultArtist, wantArtist)) return false
        if (resultTitle != null) {
            return wantTitle != null &&
                sameSong(resultTitle, wantTitle) &&
                closeDuration(resultDurationMs, wantDurationMs)
        }
        if (resultAlbum != null && wantAlbum != null) {
            val k = titleKey(resultAlbum)
            return k.isNotEmpty() &&
                k == titleKey(wantAlbum) &&
                !isOtherTake(resultAlbum, wantAlbum)
        }
        return false
    }

    fun scoreMatch(
        wantArtist: String,
        wantAlbum: String,
        wantTitle: String? = null,
        resultArtist: String,
        resultAlbum: String,
        resultTitle: String? = null,
    ): Int {
        val normWantA = foldText(wantArtist).trim()
        val normResA = foldText(resultArtist).trim()
        val artists = normWantA.split(artistSeparators).map { it.trim() }.filter { it.isNotEmpty() }
        for (a in artists) {
            if (!normResA.contains(a)) return -1
        }

        var score = 0
        if (wantTitle != null && resultTitle != null) {
            val tWant = titleKey(wantTitle)
            val tRes = titleKey(resultTitle)
            score += when {
                tWant == tRes -> 15
                tWant.contains(tRes) || tRes.contains(tWant) -> 7
                else -> -10
            }
        }

        val cleanWantAl = titleKey(wantAlbum)
        val cleanResAl = titleKey(resultAlbum)
        if (cleanWantAl == cleanResAl) {
            score += 20
        } else if (cleanWantAl.contains(cleanResAl) || cleanResAl.contains(cleanWantAl)) {
            score += 10
        }

        val wantCombined = foldText("$normWantA $wantAlbum ${wantTitle.orEmpty()}")
        val resCombined = foldText("$normResA $resultAlbum ${resultTitle.orEmpty()}")
        if (isOtherTake(resCombined, wantCombined)) score -= 3

        for (cw in compilationWords) {
            if (resCombined.contains(cw) && !wantCombined.contains(cw)) return -1
        }
        return score
    }
}

/**
 * Resolves Apple Music Catalog API, Apple Music web scrape, Tidal video covers,
 * and Artist editorial banners with strict metadata matching (`MediaMatch.strictMatch`),
 * HLS-to-MP4 resolution + in-place `tfdt` timeline rebasing, and 300 MB LRU caching
 * indexed in `AppJsonStore("animated_artwork_index_v2")`.
 */
@Singleton
class AnimatedArtworkService @Inject constructor(
    @ApplicationContext private val context: Context,
    private val http: OkHttpClient,
    private val json: Json,
    private val settingsRepository: SettingsRepository,
    private val jsonStore: AppJsonStore,
    private val appleWebToken: AppleWebToken,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mediaCacheDir: File by lazy { File(context.cacheDir, "animated_artwork").apply { mkdirs() } }

    private val memoryCache = ConcurrentHashMap<String, AnimatedArtwork>()
    private val inFlight = ConcurrentHashMap<String, Deferred<AnimatedArtwork?>>()
    private val directMp4Cache = ConcurrentHashMap<String, Deferred<String?>>()
    private val localFileCache = ConcurrentHashMap<String, Deferred<String?>>()
    private val rebasedPaths = ConcurrentHashMap<String, Boolean>()

    private val junkParen = Regex(
        """\s*[\(\[][^\]\)]*(video|audio|lyrics|official|hq|hd|remastered|feat\.|ft\.)[^\]\)]*[\)\]]""",
        RegexOption.IGNORE_CASE,
    )

    fun keyForSong(song: SongEntity): String =
        trackOrAlbumKey(song.artist, song.album, song.title)

    fun keyForMetadata(artist: String?, album: String?, title: String?): String =
        trackOrAlbumKey(artist, album, title)

    fun artistKey(artist: String): String = "artist:${artist.trim().lowercase()}"

    fun getCachedSync(key: String): AnimatedArtwork? {
        val inMem = memoryCache[key] ?: return null
        if (inMem.isExpired) return null
        return pruneMissingLocalFiles(inMem)
    }

    fun getCachedSongSync(song: SongEntity): AnimatedArtwork? = getCachedSync(keyForSong(song))

    suspend fun isNetworkPermitted(settings: AppSettingsState? = null): Boolean {
        val s = settings ?: settingsRepository.settings.first()
        if (!s.enableInternet) return false
        return when (s.animatedArtworkMode) {
            AnimatedArtworkMode.Never -> false
            AnimatedArtworkMode.WifiOnly -> !isNetworkMetered()
            AnimatedArtworkMode.Always -> true
        }
    }

    private fun isNetworkMetered(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        return cm?.isActiveNetworkMetered == true
    }

    /**
     * Backward-compatible signature returning [MotionArtworkResult].
     */
    suspend fun resolveForSong(
        title: String,
        artist: String?,
        album: String?,
    ): MotionArtworkResult? = resolveForMetadata(
        artist = artist,
        album = album,
        title = title,
        durationMs = null,
    )?.toMotionArtworkResult()

    suspend fun resolveForSong(song: SongEntity): AnimatedArtwork? {
        val settings = settingsRepository.settings.first()
        if (settings.animatedArtworkMode == AnimatedArtworkMode.Never) return null
        if (!settings.animatedArtworkSource.usesApple) return null
        return resolveForMetadata(
            artist = song.artist?.takeIf { it.isNotBlank() },
            album = song.album?.takeIf { it.isNotBlank() },
            title = song.title,
            durationMs = song.durationMs,
        )
    }

    suspend fun resolveForMetadata(
        artist: String?,
        album: String?,
        title: String? = null,
        durationMs: Long? = null,
    ): AnimatedArtwork? = withContext(Dispatchers.IO) {
        if (artist.isNullOrBlank() && album.isNullOrBlank()) return@withContext null
        val settings = settingsRepository.settings.first()
        if (settings.animatedArtworkMode == AnimatedArtworkMode.Never) return@withContext null

        val key = trackOrAlbumKey(artist, album, title)
        getCached(key)?.let { cached ->
            if (!cached.hasMotion) return@withContext null
            triggerBackgroundDownload(cached, settings)
            return@withContext cached
        }

        inFlight[key]?.let { return@withContext it.await() }
        val deferred = async {
            performResolve(
                key = key,
                artist = artist,
                album = album,
                title = title,
                durationMs = durationMs,
                settings = settings,
            )
        }
        inFlight[key] = deferred
        try {
            deferred.await()
        } finally {
            inFlight.remove(key, deferred)
        }
    }

    suspend fun resolveForArtist(artistName: String): AnimatedArtwork? = withContext(Dispatchers.IO) {
        if (artistName.isBlank()) return@withContext null
        val settings = settingsRepository.settings.first()
        if (settings.animatedArtworkMode == AnimatedArtworkMode.Never) return@withContext null

        val key = artistKey(artistName)
        getCached(key)?.let { cached ->
            if (!cached.hasMotion) return@withContext null
            triggerBackgroundDownload(cached, settings)
            return@withContext cached
        }

        inFlight[key]?.let { return@withContext it.await() }
        val deferred = async {
            performArtistResolve(key = key, artist = artistName, settings = settings)
        }
        inFlight[key] = deferred
        try {
            deferred.await()
        } finally {
            inFlight.remove(key, deferred)
        }
    }

    suspend fun resolveByUrl(url: String): AnimatedArtwork? = withContext(Dispatchers.IO) {
        val cleanUrl = url.trim()
        if (!cleanUrl.contains("music.apple.com", ignoreCase = true)) return@withContext null
        val settings = settingsRepository.settings.first()
        val key = "url:${cleanUrl.lowercase()}"
        getCached(key)?.let { cached ->
            if (!cached.hasMotion) return@withContext null
            triggerBackgroundDownload(cached, settings)
            return@withContext cached
        }

        val (sqRaw, tallRaw) = scrapeAppleMusicPage(cleanUrl)
        val sqMp4 = sqRaw?.let { directMp4For(it) }
        val tallMp4 = tallRaw?.let { directMp4For(it) }
        val hasMotion = sqMp4 != null || tallMp4 != null || sqRaw != null || tallRaw != null
        val art = AnimatedArtwork(
            key = key,
            urlSquare = sqMp4 ?: sqRaw,
            urlTall = tallMp4 ?: tallRaw,
            fetchedAt = System.currentTimeMillis(),
            hasMotion = hasMotion,
        )
        saveCache(art)
        if (hasMotion) {
            triggerBackgroundDownload(art, settings)
            art
        } else null
    }

    private suspend fun performResolve(
        key: String,
        artist: String?,
        album: String?,
        title: String?,
        durationMs: Long?,
        settings: AppSettingsState,
    ): AnimatedArtwork? {
        if (!isNetworkPermitted(settings)) return null

        val cleanArtist = cleanMetadata(artist.orEmpty())
        val cleanAlbum = cleanMetadata(album.orEmpty())
        val cleanTitle = cleanMetadata(title.orEmpty())
        var failed = false

        // 1. Apple Catalog API with editorialVideo
        val storefront = (settings.contentRegion ?: "US").lowercase()
        val token = appleWebToken.getToken()
        if (token != null) {
            val types = buildList {
                if (cleanAlbum.isNotEmpty()) add("albums")
                if (cleanTitle.isNotEmpty()) add("songs")
            }
            for (type in types) {
                val q = "$cleanArtist ${if (type == "albums") cleanAlbum else cleanTitle}".trim()
                if (q.isBlank()) continue
                val url = "https://amp-api.music.apple.com/v1/catalog/$storefront/search".toHttpUrl().newBuilder()
                    .addQueryParameter("term", q)
                    .addQueryParameter("types", type)
                    .addQueryParameter("limit", "10")
                    .addQueryParameter("extend", "editorialVideo")
                    .apply { if (type == "songs") addQueryParameter("include", "albums") }
                    .build()

                val resp = executeHttp(
                    Request.Builder()
                        .url(url)
                        .header("Authorization", "Bearer $token")
                        .header("Origin", "https://music.apple.com")
                        .header("Referer", "https://music.apple.com/")
                        .build(),
                    timeoutMs = 8_000L,
                )
                if (resp == null) {
                    failed = true
                    continue
                }
                if (resp.code == 401 || resp.code == 403) {
                    appleWebToken.invalidate()
                    continue
                }
                if (resp.code == 429 || resp.code >= 500) {
                    failed = true
                    continue
                }
                if (resp.code != 200 || resp.body == null) continue

                val dataArr = runCatching {
                    json.parseToJsonElement(resp.body).jsonObject["results"]?.jsonObject?.get(type)
                        ?.jsonObject?.get("data")?.jsonArray
                }.getOrNull() ?: continue

                var bestItem: JsonObject? = null
                var bestScore = -1
                for (el in dataArr) {
                    val obj = el as? JsonObject ?: continue
                    val attr = obj["attributes"] as? JsonObject ?: continue
                    val rArtist = attr["artistName"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    val rAlbum = (if (type == "albums") attr["name"] else attr["albumName"])
                        ?.jsonPrimitive?.contentOrNull.orEmpty()
                    val rTitle = if (type == "songs") attr["name"]?.jsonPrimitive?.contentOrNull else null
                    val rDurMs = attr["durationInMillis"]?.jsonPrimitive?.doubleOrNull?.toLong()

                    val ok = MediaMatch.strictMatch(
                        wantArtist = cleanArtist,
                        resultArtist = rArtist,
                        wantAlbum = if (type == "albums") cleanAlbum else null,
                        resultAlbum = if (type == "albums") rAlbum else null,
                        wantTitle = cleanTitle.takeIf { it.isNotEmpty() },
                        resultTitle = rTitle,
                        wantDurationMs = durationMs,
                        resultDurationMs = rDurMs,
                    )
                    if (!ok) continue

                    val sc = MediaMatch.scoreMatch(
                        wantArtist = cleanArtist,
                        wantAlbum = if (type == "albums") cleanAlbum else cleanTitle,
                        wantTitle = cleanTitle.takeIf { it.isNotEmpty() },
                        resultArtist = rArtist,
                        resultAlbum = rAlbum,
                        resultTitle = rTitle,
                    )
                    if (sc >= 0 && sc > bestScore) {
                        bestScore = sc
                        bestItem = obj
                    }
                }

                if (bestItem != null) {
                    val attr = bestItem["attributes"] as? JsonObject
                    val edVideo = (attr?.get("editorialVideo") as? JsonObject)
                        ?: (bestItem["relationships"] as? JsonObject)?.get("albums")?.jsonObject
                            ?.get("data")?.jsonArray?.firstOrNull()?.jsonObject
                            ?.get("attributes")?.jsonObject?.get("editorialVideo")?.jsonObject
                    if (edVideo != null) {
                        val sqM3u8 = extractVideoUrl(edVideo, "motionDetailSquare", "motionSquareVideo1x1")
                        val tlM3u8 = extractVideoUrl(edVideo, "motionDetailTall", "motionTallVideo3x4")
                        val sqMp4 = sqM3u8?.let { directMp4For(it) ?: it }
                        val tlMp4 = tlM3u8?.let { directMp4For(it) ?: it }
                        if (sqMp4 != null || tlMp4 != null) {
                            val art = AnimatedArtwork(
                                key = key,
                                artist = artist,
                                album = album,
                                urlSquare = sqMp4,
                                urlTall = tlMp4,
                                fetchedAt = System.currentTimeMillis(),
                                hasMotion = true,
                            )
                            saveCache(art)
                            triggerBackgroundDownload(art, settings)
                            return art
                        }
                    }
                }
            }
        } else {
            failed = true
        }

        // 2. Apple Music page scrape fallback (iTunes Search -> Apple Music HTML)
        val pageUrls = buildList {
            if (cleanAlbum.isNotEmpty()) {
                searchAppleMusicAlbumUrl(cleanArtist, cleanAlbum)?.let(::add)
            }
            if (cleanTitle.isNotEmpty()) {
                searchAppleMusicSongUrl(cleanArtist, cleanTitle, durationMs)?.let(::add)
            }
        }
        for (pageUrl in pageUrls) {
            val (sqRaw, tlRaw) = scrapeAppleMusicPage(pageUrl)
            val sqMp4 = sqRaw?.let { directMp4For(it) ?: it }
            val tlMp4 = tlRaw?.let { directMp4For(it) ?: it }
            if (sqMp4 != null || tlMp4 != null) {
                val art = AnimatedArtwork(
                    key = key,
                    artist = artist,
                    album = album,
                    urlSquare = sqMp4,
                    urlTall = tlMp4,
                    fetchedAt = System.currentTimeMillis(),
                    hasMotion = true,
                )
                saveCache(art)
                triggerBackgroundDownload(art, settings)
                return art
            }
        }

        // 3. Tidal video covers fallback
        if (cleanAlbum.isNotEmpty()) {
            val cc = (settings.contentRegion ?: "US").uppercase()
            val q = "$cleanArtist $cleanAlbum".trim()
            val url = "https://api.tidal.com/v1/search".toHttpUrl().newBuilder()
                .addQueryParameter("query", q)
                .addQueryParameter("limit", "10")
                .addQueryParameter("types", "ALBUMS")
                .addQueryParameter("countryCode", cc)
                .build()
            val resp = executeHttp(
                Request.Builder().url(url).header("X-Tidal-Token", TIDAL_TOKEN).build(),
                timeoutMs = 8_000L,
            )
            if (resp == null || resp.code == 429 || resp.code >= 500) {
                failed = true
            } else if (resp.code == 200 && resp.body != null) {
                val items = runCatching {
                    json.parseToJsonElement(resp.body).jsonObject["albums"]?.jsonObject?.get("items")?.jsonArray
                }.getOrNull().orEmpty()
                for (el in items) {
                    val item = el as? JsonObject ?: continue
                    val rArtist = (item["artist"] as? JsonObject)?.get("name")?.jsonPrimitive?.contentOrNull.orEmpty()
                    val rAlbum = item["title"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    if (!MediaMatch.strictMatch(
                            wantArtist = cleanArtist,
                            resultArtist = rArtist,
                            wantAlbum = cleanAlbum,
                            resultAlbum = rAlbum,
                        )
                    ) continue
                    val sc = MediaMatch.scoreMatch(
                        wantArtist = cleanArtist,
                        wantAlbum = cleanAlbum,
                        wantTitle = cleanTitle.takeIf { it.isNotEmpty() },
                        resultArtist = rArtist,
                        resultAlbum = rAlbum,
                    )
                    if (sc >= 0) {
                        val uuid = item["videoCover"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: continue
                        val path = uuid.replace('-', '/')
                        val mp4Url = "https://resources.tidal.com/videos/$path/1280x1280.mp4"
                        val art = AnimatedArtwork(
                            key = key,
                            artist = artist,
                            album = album,
                            urlSquare = mp4Url,
                            fetchedAt = System.currentTimeMillis(),
                            hasMotion = true,
                        )
                        saveCache(art)
                        triggerBackgroundDownload(art, settings)
                        return art
                    }
                }
            }
        }

        if (failed) return null

        // 4. Clean negative miss (cached for 2 days)
        saveCache(
            AnimatedArtwork(
                key = key,
                artist = artist,
                album = album,
                fetchedAt = System.currentTimeMillis(),
                hasMotion = false,
            )
        )
        return null
    }

    private suspend fun performArtistResolve(
        key: String,
        artist: String,
        settings: AppSettingsState,
    ): AnimatedArtwork? {
        if (!isNetworkPermitted(settings)) return null
        val token = appleWebToken.getToken() ?: return null
        val storefront = (settings.contentRegion ?: "US").lowercase()
        val base = "https://amp-api.music.apple.com/v1/catalog/$storefront"

        suspend fun appleGet(path: String, params: Map<String, String>): JsonObject? {
            val builder = "$base$path".toHttpUrl().newBuilder()
            params.forEach { (k, v) -> builder.addQueryParameter(k, v) }
            val resp = executeHttp(
                Request.Builder()
                    .url(builder.build())
                    .header("Authorization", "Bearer $token")
                    .header("Origin", "https://music.apple.com")
                    .header("Referer", "https://music.apple.com/")
                    .build(),
                timeoutMs = 8_000L,
            ) ?: return null
            if (resp.code == 401 || resp.code == 403) {
                appleWebToken.invalidate()
                return null
            }
            if (resp.code != 200 || resp.body == null) return null
            return runCatching { json.parseToJsonElement(resp.body).jsonObject }.getOrNull()
        }

        val cleanArtist = cleanMetadata(artist)
        val search = appleGet("/search", mapOf("term" to cleanArtist, "types" to "artists", "limit" to "5"))
            ?: return null
        val wanted = MediaMatch.titleKey(cleanArtist)
        val artistId = if (wanted.isEmpty()) null else {
            search["results"]?.jsonObject?.get("artists")?.jsonObject?.get("data")?.jsonArray
                ?.mapNotNull { it as? JsonObject }
                ?.firstOrNull { obj ->
                    val name = obj["attributes"]?.jsonObject?.get("name")?.jsonPrimitive?.contentOrNull.orEmpty()
                    MediaMatch.titleKey(name) == wanted
                }
                ?.get("id")?.jsonPrimitive?.contentOrNull
        }

        var art: AnimatedArtwork? = null
        if (artistId != null) {
            val detail = appleGet(
                "/artists/$artistId",
                mapOf("extend" to "editorialVideo,editorialArtwork,artistBio", "views" to "latest-release"),
            ) ?: return null
            val attrs = detail["data"]?.jsonArray?.firstOrNull()?.jsonObject?.get("attributes") as? JsonObject
            if (attrs != null) {
                art = AnimatedArtwork.fromArtistEditorial(attrs, key = key, artist = artist)
            }
        }

        val result = art ?: AnimatedArtwork(
            key = key,
            artist = artist,
            fetchedAt = System.currentTimeMillis(),
            hasMotion = false,
        )
        saveCache(result)
        if (!result.hasMotion) return null
        triggerBackgroundDownload(result, settings)
        return result
    }

    private fun searchAppleMusicAlbumUrl(artist: String, album: String): String? {
        val q = URLEncoder.encode("$artist $album".trim(), "UTF-8")
        val body = fetchText("https://itunes.apple.com/search?term=$q&entity=album&limit=5", USER_AGENT) ?: return null
        val results = runCatching { json.parseToJsonElement(body).jsonObject["results"]?.jsonArray }.getOrNull() ?: return null
        for (el in results) {
            val obj = el as? JsonObject ?: continue
            val viewUrl = obj["collectionViewUrl"]?.jsonPrimitive?.contentOrNull ?: continue
            val rArtist = obj["artistName"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val rAlbum = obj["collectionName"]?.jsonPrimitive?.contentOrNull.orEmpty()
            if (MediaMatch.strictMatch(wantArtist = artist, resultArtist = rArtist, wantAlbum = album, resultAlbum = rAlbum)) {
                return viewUrl
            }
        }
        return null
    }

    private fun searchAppleMusicSongUrl(artist: String, title: String, durationMs: Long?): String? {
        val q = URLEncoder.encode("$artist $title".trim(), "UTF-8")
        val body = fetchText("https://itunes.apple.com/search?term=$q&entity=song&limit=5", USER_AGENT) ?: return null
        val results = runCatching { json.parseToJsonElement(body).jsonObject["results"]?.jsonArray }.getOrNull() ?: return null
        for (el in results) {
            val obj = el as? JsonObject ?: continue
            val viewUrl = obj["collectionViewUrl"]?.jsonPrimitive?.contentOrNull
                ?: obj["trackViewUrl"]?.jsonPrimitive?.contentOrNull
                ?: continue
            val rArtist = obj["artistName"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val rTitle = obj["trackName"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val rDurMs = obj["trackTimeMillis"]?.jsonPrimitive?.doubleOrNull?.toLong()
            if (MediaMatch.strictMatch(
                    wantArtist = artist,
                    resultArtist = rArtist,
                    wantTitle = title,
                    resultTitle = rTitle,
                    wantDurationMs = durationMs,
                    resultDurationMs = rDurMs,
                )
            ) {
                return viewUrl
            }
        }
        return null
    }

    private fun scrapeAppleMusicPage(pageUrl: String): Pair<String?, String?> {
        val html = fetchText(pageUrl, USER_AGENT, timeoutMs = 10_000L) ?: return null to null
        var squareUrl: String? = null
        var tallUrl: String? = null

        val scriptRegex = Regex("""<script[^>]*type=["']application/json["'][^>]*>(.*?)</script>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        for (match in scriptRegex.findAll(html)) {
            val content = match.groupValues[1]
            if (!content.contains("mvod.itunes.apple.com")) continue
            val parsed = runCatching { json.parseToJsonElement(content) }.getOrNull() ?: continue
            fun walk(el: JsonElement) {
                when (el) {
                    is JsonObject -> {
                        (el["videoArtwork"] as? JsonObject)?.get("dictionary")?.let { dict ->
                            if (dict is JsonObject) {
                                squareUrl = squareUrl ?: (dict["motionDetailSquare"] as? JsonObject)?.get("video")?.jsonPrimitive?.contentOrNull
                            }
                        }
                        (el["tallVideoArtwork"] as? JsonObject)?.get("dictionary")?.let { dict ->
                            if (dict is JsonObject) {
                                tallUrl = tallUrl ?: (dict["motionDetailTall"] as? JsonObject)?.get("video")?.jsonPrimitive?.contentOrNull
                            }
                        }
                        (el["editorialVideo"] as? JsonObject)?.let { ev ->
                            squareUrl = squareUrl ?: (ev["motionDetailSquare"] as? JsonObject)?.get("video")?.jsonPrimitive?.contentOrNull
                            tallUrl = tallUrl ?: (ev["motionDetailTall"] as? JsonObject)?.get("video")?.jsonPrimitive?.contentOrNull
                        }
                        el.values.forEach(::walk)
                    }
                    is JsonArray -> el.forEach(::walk)
                    else -> Unit
                }
            }
            walk(parsed)
        }

        if (squareUrl == null || tallUrl == null) {
            val m3u8Regex = Regex("""https://mvod\.itunes\.apple\.com/itunes-assets/[^\s"'<>]+\.m3u8""")
            for (u in m3u8Regex.findAll(html).map { it.value }.toSet()) {
                if (u.contains("Square") || squareUrl == null) {
                    if (squareUrl == null) squareUrl = u
                } else if (u.contains("Tall") || tallUrl == null) {
                    if (tallUrl == null) tallUrl = u
                }
            }
        }
        return squareUrl to tallUrl
    }

    suspend fun directMp4For(url: String): String? {
        if (url.endsWith(".mp4", ignoreCase = true)) return url
        directMp4Cache[url]?.let { return it.await() }
        val deferred = scope.async { resolveHlsToMp4(url) }
        directMp4Cache[url] = deferred
        val resolved = deferred.await()
        if (resolved == null) directMp4Cache.remove(url, deferred)
        return resolved
    }

    private fun resolveHlsToMp4(masterUrl: String): String? {
        if (masterUrl.endsWith(".mp4", ignoreCase = true)) return masterUrl
        val master = fetchText(masterUrl, USER_AGENT) ?: return null
        val lines = master.lines()
        val variants = mutableListOf<Pair<Int, String>>()
        for (i in lines.indices) {
            val line = lines[i].trim()
            if (!line.startsWith("#EXT-X-STREAM-INF:")) continue
            val w = Regex("""RESOLUTION=(\d+)x\d+""").find(line)?.groupValues?.get(1)?.toIntOrNull() ?: 0
            val next = lines.getOrNull(i + 1)?.trim()
            if (!next.isNullOrEmpty() && !next.startsWith("#")) {
                variants += w to next
            }
        }
        if (variants.isEmpty()) return null
        variants.sortBy { abs(it.first - 768) }
        val variantUrl = resolveUri(masterUrl, variants.first().second)
        val variantBody = fetchText(variantUrl, USER_AGENT) ?: return null
        val mp4Rel = Regex("""URI="([^"]+\.mp4)"""")
            .find(variantBody)?.groupValues?.get(1)
            ?: Regex("""([^\s#]+\.mp4)""").find(variantBody)?.groupValues?.get(1)
            ?: return null
        return resolveUri(variantUrl, mp4Rel)
    }

    private fun resolveUri(base: String, rel: String): String =
        runCatching { URI(base).resolve(rel).toString() }
            .getOrElse { if (rel.startsWith("http")) rel else base.substringBeforeLast('/') + "/" + rel.trimStart('/') }

    private fun triggerBackgroundDownload(artwork: AnimatedArtwork, settings: AppSettingsState) {
        scope.launch {
            if (!isNetworkPermitted(settings)) return@launch
            var modified = false
            var localSq = artwork.localPathSquare?.takeIf { File(it).exists() }
            var localTl = artwork.localPathTall?.takeIf { File(it).exists() }

            if (artwork.urlSquare != null && localSq == null) {
                localFileFor(artwork.urlSquare)?.let {
                    localSq = it
                    modified = true
                }
            }
            if (settings.immersiveBackground && artwork.urlTall != null && localTl == null) {
                localFileFor(artwork.urlTall)?.let {
                    localTl = it
                    modified = true
                }
            }
            if (modified) {
                saveCache(artwork.copy(localPathSquare = localSq, localPathTall = localTl))
                evictCacheIfOverLimit(settings.animatedArtworkCacheLimitMb)
            }
        }
    }

    suspend fun localFileFor(url: String): String? {
        localFileCache[url]?.let { existing ->
            val path = existing.await()
            if (path != null && File(path).exists()) return path
            localFileCache.remove(url, existing)
        }
        val deferred = scope.async {
            val mp4 = if (url.endsWith(".mp4", ignoreCase = true)) url else directMp4For(url)
            val resolvedUrl = mp4 ?: return@async null
            val out = File(mediaCacheDir, "${md5Hex(resolvedUrl)}.mp4")
            if (out.exists() && out.length() > 8L) {
                ensureTimeline(out.absolutePath)
                return@async out.absolutePath
            }
            downloadMp4ToCache(resolvedUrl, out)
        }
        localFileCache[url] = deferred
        val path = deferred.await()
        if (path == null) localFileCache.remove(url, deferred)
        return path
    }

    private fun downloadMp4ToCache(url: String, out: File): String? {
        val part = File(mediaCacheDir, "${out.name}.part")
        return runCatching {
            val client = http.newBuilder().callTimeout(20_000L, TimeUnit.MILLISECONDS).build()
            client.newCall(Request.Builder().url(url).build()).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body ?: return null
                val bytes = body.bytes()
                if (bytes.size > MAX_DOWNLOAD_BYTES) return null
                if (bytes.size < 8 || String(bytes, 4, 4, Charsets.US_ASCII) != "ftyp") return null
                part.writeBytes(bytes)
                rebaseTimeline(part.absolutePath)
                if (out.exists()) out.delete()
                if (!part.renameTo(out)) {
                    part.copyTo(out, overwrite = true)
                    part.delete()
                }
                out.absolutePath
            }
        }.onFailure {
            part.delete()
        }.getOrNull()
    }

    fun ensureTimeline(path: String) {
        if (rebasedPaths.putIfAbsent(path, true) == null) {
            rebaseTimeline(path)
        }
    }

    private fun evictCacheIfOverLimit(limitMb: Int) {
        val limitBytes = limitMb.coerceAtLeast(50).toLong() * 1024L * 1024L
        val files = mediaCacheDir.listFiles()?.filter { it.isFile && !it.name.endsWith(".part") } ?: return
        var total = files.sumOf { it.length() }
        if (total <= limitBytes) return
        for (f in files.sortedBy { it.lastModified() }) {
            if (total <= limitBytes) break
            val len = f.length()
            if (f.delete()) total -= len
        }
    }

    suspend fun clearCache() = withContext(Dispatchers.IO) {
        memoryCache.clear()
        localFileCache.clear()
        directMp4Cache.clear()
        rebasedPaths.clear()
        runCatching {
            mediaCacheDir.listFiles()?.forEach { it.delete() }
        }
        jsonStore.remove(INDEX_KEY)
    }

    suspend fun getCacheSizeBytes(): Long = withContext(Dispatchers.IO) {
        mediaCacheDir.listFiles()?.filter { it.isFile }?.sumOf { it.length() } ?: 0L
    }

    private suspend fun getCached(key: String): AnimatedArtwork? {
        memoryCache[key]?.let { inMem ->
            if (!inMem.isExpired) return pruneMissingLocalFiles(inMem)
        }
        val index = loadIndex()
        val entry = index[key] ?: return null
        if (entry.isExpired) return null
        memoryCache[key] = entry
        return pruneMissingLocalFiles(entry)
    }

    private fun pruneMissingLocalFiles(art: AnimatedArtwork): AnimatedArtwork {
        val sqMissing = !art.localPathSquare.isNullOrBlank() && !File(art.localPathSquare).exists()
        val tlMissing = !art.localPathTall.isNullOrBlank() && !File(art.localPathTall).exists()
        if (!sqMissing && !tlMissing) return art
        val updated = art.copy(
            localPathSquare = if (sqMissing) null else art.localPathSquare,
            localPathTall = if (tlMissing) null else art.localPathTall,
        )
        memoryCache[art.key] = updated
        return updated
    }

    private suspend fun loadIndex(): Map<String, AnimatedArtwork> {
        return jsonStore.getJson<Map<String, AnimatedArtwork>>(INDEX_KEY) ?: emptyMap()
    }

    private suspend fun saveCache(artwork: AnimatedArtwork) {
        memoryCache[artwork.key] = artwork
        val map = loadIndex().toMutableMap()
        map[artwork.key] = artwork
        val trimmed = if (map.size > MAX_INDEX_ENTRIES) {
            map.entries.sortedByDescending { it.value.fetchedAt }
                .take(MAX_INDEX_ENTRIES)
                .associate { it.key to it.value }
        } else {
            map
        }
        jsonStore.putJson(INDEX_KEY, trimmed)
    }

    private fun trackOrAlbumKey(artist: String?, album: String?, title: String?): String {
        val a = artist?.trim().orEmpty().lowercase()
        val al = album?.trim().orEmpty().lowercase()
        val t = title?.trim().orEmpty().lowercase()
        return if (al.isNotEmpty() && al != "unknown album") {
            "album:$a:$al"
        } else {
            "track:$a:$t"
        }
    }

    private fun cleanMetadata(text: String): String =
        text.replace(junkParen, "").trim()

    private fun extractVideoUrl(obj: JsonObject, vararg keys: String): String? {
        for (k in keys) {
            val u = (obj[k] as? JsonObject)?.get("video")?.jsonPrimitive?.contentOrNull
            if (!u.isNullOrBlank()) return u
        }
        return null
    }

    private data class HttpResp(val code: Int, val body: String?)

    private fun executeHttp(req: Request, timeoutMs: Long): HttpResp? = runCatching {
        val client = http.newBuilder().callTimeout(timeoutMs, TimeUnit.MILLISECONDS).build()
        client.newCall(req).execute().use { resp ->
            HttpResp(resp.code, if (resp.isSuccessful) resp.body?.string() else null)
        }
    }.getOrNull()

    private fun fetchText(url: String, userAgent: String, timeoutMs: Long = 8_000L): String? {
        val resp = executeHttp(Request.Builder().url(url).header("User-Agent", userAgent).build(), timeoutMs)
        return if (resp != null && resp.code in 200..299) resp.body else null
    }

    private fun md5Hex(s: String): String =
        MessageDigest.getInstance("MD5").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

    companion object {
        private const val INDEX_KEY = "animated_artwork_index_v2"
        private const val MAX_INDEX_ENTRIES = 2_000
        private const val MAX_DOWNLOAD_BYTES = 15 * 1024 * 1024
        private const val TIDAL_TOKEN = "CzET4vdadNUFQ5JU"
        private const val USER_AGENT =
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Safari/605.1.15"

        /**
         * Shifts each fragment's decode time (`tfdt`) in an HLS-sourced fragmented MP4
         * so the video starts at `t = 0`, preventing a frozen first frame on loop.
         */
        fun rebaseTimeline(path: String) {
            runCatching {
                val file = File(path)
                if (!file.exists()) return
                RandomAccessFile(file, "rw").use { raf ->
                    val len = raf.length()
                    var base: Long? = null
                    var pos = 0L
                    val head = ByteArray(8)
                    while (pos + 8L <= len) {
                        raf.seek(pos)
                        raf.readFully(head)
                        val size = ByteBuffer.wrap(head, 0, 4).order(ByteOrder.BIG_ENDIAN).int.toLong() and 0xFFFF_FFFFL
                        if (size < 8L || pos + size > len) break
                        val type = String(head, 4, 4, Charsets.US_ASCII)
                        if (type == "moof") {
                            val moof = ByteArray(size.toInt())
                            raf.seek(pos)
                            raf.readFully(moof)
                            val buf = ByteBuffer.wrap(moof).order(ByteOrder.BIG_ENDIAN)
                            var changed = false
                            for (traf in childBoxes(moof, 8, moof.size, "traf")) {
                                val trafSize = buf.getInt(traf)
                                val trafEnd = (traf + trafSize).coerceAtMost(moof.size)
                                for (tfdt in childBoxes(moof, traf + 8, trafEnd, "tfdt")) {
                                    if (tfdt + 16 > moof.size) continue
                                    val version = moof[tfdt + 8].toInt() and 0xFF
                                    if (version == 1) {
                                        if (tfdt + 20 > moof.size) continue
                                        val value = buf.getLong(tfdt + 12)
                                        if (base == null) base = value
                                        if (base == 0L) return
                                        buf.putLong(tfdt + 12, (value - base!!).coerceAtLeast(0L))
                                        changed = true
                                    } else {
                                        val value = buf.getInt(tfdt + 12).toLong() and 0xFFFF_FFFFL
                                        if (base == null) base = value
                                        if (base == 0L) return
                                        buf.putInt(tfdt + 12, (value - base!!).coerceAtLeast(0L).toInt())
                                        changed = true
                                    }
                                }
                            }
                            if (changed) {
                                raf.seek(pos)
                                raf.write(moof)
                            }
                        }
                        pos += size
                    }
                }
            }
        }

        private fun childBoxes(bytes: ByteArray, start: Int, end: Int, targetType: String): List<Int> {
            val out = mutableListOf<Int>()
            val buf = ByteBuffer.wrap(bytes).order(ByteOrder.BIG_ENDIAN)
            var i = start
            while (i + 8 <= end) {
                val size = buf.getInt(i)
                if (size < 8) break
                if (String(bytes, i + 4, 4, Charsets.US_ASCII) == targetType) {
                    out += i
                }
                i += size
            }
            return out
        }
    }
}
