package com.looper.music.features.online

import android.content.Context
import android.telephony.TelephonyManager
import com.looper.music.BuildConfig
import com.looper.music.core.preferences.AppJsonStore
import com.looper.music.data.settings.SettingsRepository
import com.looper.music.features.microg.AccountAuth
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.random.Random

typealias AuthSession = com.looper.music.features.microg.AuthSession
typealias PlayerClient = PlayerClientIdentity
typealias InnerTube = InnerTubeClient

@Serializable
data class OnlineTrack(
    val videoId: String,
    val title: String,
    val artist: String,
    val album: String? = null,
    val durationText: String? = null,
    val durationSeconds: Int = 0,
    val thumbnailUrl: String? = null,
    val playlistId: String? = null,
)

data class PlayerClientIdentity(
    val name: String,
    val version: String,
    val id: String,
    val userAgent: String,
    val sendsNonce: Boolean = false,
    val extraClientFields: Map<String, Any> = emptyMap(),
)

object InnerTubeClients {
    const val API_KEY = "AIzaSyAO_FJ2SlqU8Q4STEHLGCilw_Y9_11qcW8"
    const val WEB_VERSION = "2.20260903.01.00"
    const val REMIX_VERSION = "1.20260901.12.00"
    const val BROWSER_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"

    val visionOs = PlayerClientIdentity(
        name = "VISIONOS",
        version = "1.02",
        id = "101",
        sendsNonce = true,
        userAgent = "com.google.visionos.youtube/1.02(RealityDevice14,1; U; CPU visionOS 25_6_0 like Mac OS X; GB)",
        extraClientFields = mapOf(
            "clientScreen" to "WATCH",
            "platform" to "MOBILE",
            "deviceMake" to "Apple",
            "deviceModel" to "RealityDevice14,1",
            "osName" to "visionOS",
            "osVersion" to "25.6.0.23O471",
        ),
    )

    val androidVr = PlayerClientIdentity(
        name = "ANDROID_VR",
        version = "1.65.10",
        id = "28",
        userAgent = "com.google.android.apps.youtube.vr.oculus/1.65.10 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
        extraClientFields = mapOf(
            "androidSdkVersion" to 32,
            "deviceMake" to "Oculus",
            "deviceModel" to "Quest 3",
            "osName" to "Android",
            "osVersion" to "12L",
        ),
    )

    val ios = PlayerClientIdentity(
        name = "IOS",
        version = "21.02.3",
        id = "5",
        userAgent = "com.google.ios.youtube/21.02.3 (iPhone16,2; U; CPU iOS 18_1_0 like Mac OS X)",
        extraClientFields = mapOf(
            "deviceMake" to "Apple",
            "deviceModel" to "iPhone16,2",
            "osName" to "iPhone",
            "osVersion" to "18.1.0.22B83",
        ),
    )

    val fallbackOrder = listOf(visionOs, androidVr, ios)

    fun userAgentFor(url: String): String {
        val c = url.toHttpUrlOrNull()?.queryParameter("c")?.uppercase()
        return when (c) {
            "VISIONOS" -> visionOs.userAgent
            "ANDROID_VR" -> androidVr.userAgent
            "IOS" -> ios.userAgent
            else -> BROWSER_UA
        }
    }
}

class InnerTubeException(
    message: String,
    val status: Int? = null,
) : Exception("InnerTubeException($status): $message")

class OnlineHoldException : Exception("Online requests are on hold (rate limited)")

class StreamUnavailableException(message: String) : Exception(message)

@Serializable
private data class VisitorCacheRecord(
    val vd: String? = null,
    val at: Long = 0L,
    val vetted: Boolean = false,
)

/**
 * Shared InnerTube transport: 6h visitor_id cache in [AppJsonStore] (`online_visitor`),
 * max 4 visitor swaps per 10 min, 400 `INVALID_ARGUMENT` `en`/`US` retry, 429 `Retry-After`
 * hold (`30..1800s`), and authenticated `SAPISIDHASH` injection via [AccountAuth].
 */
@Singleton
class InnerTubeClient @Inject constructor(
    @ApplicationContext private val context: Context,
    private val http: OkHttpClient,
    private val json: Json,
    private val jsonStore: AppJsonStore,
    private val settingsRepository: SettingsRepository,
    private val accountAuth: AccountAuth,
) {
    val authSession: StateFlow<AuthSession?> = accountAuth.sessionFlow

    private val visitorMutex = Mutex()
    private val replacements = mutableListOf<Long>()

    @Volatile
    private var cachedVisitorId: String? = null

    @Volatile
    private var visitorFetchedAtMs: Long = 0L

    @Volatile
    private var _vetted: Boolean = false

    @Volatile
    private var loadedFromStore: Boolean = false

    @Volatile
    private var inFlightMint: CompletableDeferred<String>? = null

    @Volatile
    private var holdUntilMs: Long = 0L

    @Volatile
    private var plainLocale: Boolean = false

    private val _onHoldFlow = MutableStateFlow(false)
    val onHoldFlow: StateFlow<Boolean> = _onHoldFlow.asStateFlow()

    var onHoldChanged: (() -> Unit)? = null

    val currentVisitor: String?
        get() = cachedVisitorId

    val vetted: Boolean
        get() = _vetted

    val onHold: Boolean
        get() {
            val active = System.currentTimeMillis() < holdUntilMs
            if (_onHoldFlow.value != active) _onHoldFlow.value = active
            return active
        }

    private val innerTubeHttp: OkHttpClient by lazy {
        http.newBuilder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    fun saveSession(session: AuthSession?) {
        accountAuth.commitSync(session)
    }

    private suspend fun ensureLoaded() {
        if (loadedFromStore) return
        visitorMutex.withLock {
            if (loadedFromStore) return
            val record = jsonStore.getJson<VisitorCacheRecord>(STORE_KEY)
            if (record != null && !record.vd.isNullOrBlank()) {
                cachedVisitorId = record.vd
                visitorFetchedAtMs = record.at
                _vetted = record.vetted
            }
            loadedFromStore = true
        }
    }

    private suspend fun persistVisitor() {
        jsonStore.putJson(
            STORE_KEY,
            VisitorCacheRecord(
                vd = cachedVisitorId,
                at = visitorFetchedAtMs,
                vetted = _vetted,
            ),
        )
    }

    private fun deviceSimCountry(): String? = runCatching {
        val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
        val sim = tm?.simCountryIso?.takeIf { it.length == 2 }
            ?: tm?.networkCountryIso?.takeIf { it.length == 2 }
        sim?.uppercase()
    }.getOrNull()

    private suspend fun resolveCountry(): String {
        if (plainLocale) return "US"
        val configured = settingsRepository.settings.first().contentRegion
        val raw = when {
            !configured.isNullOrBlank() && Regex("^[A-Z]{2}$").matches(configured.trim().uppercase()) ->
                configured.trim().uppercase()
            else -> deviceSimCountry() ?: Locale.getDefault().country.takeIf { it.length == 2 }?.uppercase() ?: "US"
        }
        return ContentRegions.normalizeRegion(raw)
    }

    private suspend fun resolveLanguage(): String {
        if (plainLocale) return "en"
        val configured = settingsRepository.settings.first().contentLanguage
        if (!configured.isNullOrBlank()) return configured.trim().lowercase()
        return Locale.getDefault().language.ifBlank { "en" }.lowercase()
    }

    suspend fun getVisitorId(forceRefresh: Boolean = false): String? =
        runCatching { visitorData(forceRefresh = forceRefresh) }.getOrNull()

    suspend fun visitorData(forceRefresh: Boolean = false): String = withContext(Dispatchers.IO) {
        val cfg = settingsRepository.settings.first()
        if (!BuildConfig.ENABLE_ONLINE_STREAMING || !cfg.onlineEnabled) {
            throw StreamUnavailableException("online music is turned off")
        }
        ensureLoaded()
        val now = System.currentTimeMillis()
        val existing = cachedVisitorId
        if (!forceRefresh && !existing.isNullOrBlank() && now - visitorFetchedAtMs < VISITOR_TTL_MS) {
            return@withContext existing
        }
        mintSingleFlight()
    }

    private suspend fun mintSingleFlight(): String {
        val currentDeferred: CompletableDeferred<String>?
        val isCreator: Boolean
        visitorMutex.withLock {
            val existing = inFlightMint
            if (existing != null) {
                currentDeferred = existing
                isCreator = false
            } else {
                val created = CompletableDeferred<String>()
                inFlightMint = created
                currentDeferred = created
                isCreator = true
            }
        }
        if (!isCreator) return currentDeferred!!.await()
        return try {
            val minted = mintNow()
            currentDeferred!!.complete(minted)
            minted
        } catch (t: Throwable) {
            currentDeferred!!.completeExceptionally(t)
            throw t
        } finally {
            visitorMutex.withLock {
                if (inFlightMint === currentDeferred) {
                    inFlightMint = null
                }
            }
        }
    }

    private suspend fun mintNow(): String {
        val gl = resolveCountry()
        val body = mapOf(
            "context" to mapOf(
                "client" to mapOf(
                    "clientName" to "WEB",
                    "clientVersion" to InnerTubeClients.WEB_VERSION,
                    "hl" to "en",
                    "gl" to gl,
                ),
            ),
        )
        val req = Request.Builder()
            .url("https://www.youtube.com/youtubei/v1/visitor_id?prettyPrint=false")
            .post(toJsonString(body).toRequestBody(JSON_MEDIA))
            .header("User-Agent", InnerTubeClients.BROWSER_UA)
            .build()
        val (status, respBody) = innerTubeHttp.newCall(req).execute().use { resp ->
            resp.code to resp.body?.string().orEmpty()
        }
        val vd = runCatching {
            json.parseToJsonElement(respBody).jsonObject["responseContext"]
                ?.jsonObject?.get("visitorData")?.jsonPrimitive?.contentOrNull
        }.getOrNull()
        if (status != 200 || vd.isNullOrBlank()) {
            throw InnerTubeException("visitor_id mint failed", status = status)
        }
        cachedVisitorId = vd
        visitorFetchedAtMs = System.currentTimeMillis()
        _vetted = false
        persistVisitor()
        return vd
    }

    /**
     * Replaces the visitor id after a refusal. At most 4 replacements per 10 minutes.
     */
    suspend fun replaceVisitor(signedBy: String? = null): String = withContext(Dispatchers.IO) {
        val cfg = settingsRepository.settings.first()
        if (!BuildConfig.ENABLE_ONLINE_STREAMING || !cfg.onlineEnabled) {
            throw StreamUnavailableException("online music is turned off")
        }
        ensureLoaded()
        val current = cachedVisitorId
        if (signedBy != null && !current.isNullOrBlank() && signedBy != current) {
            return@withContext current
        }
        inFlightMint?.let { return@withContext it.await() }

        val now = System.currentTimeMillis()
        visitorMutex.withLock {
            replacements.removeAll { now - it > TEN_MINUTES_MS }
            if (replacements.size >= MAX_VISITOR_SWAPS_PER_10M) {
                throw InnerTubeException("visitor replacement budget used up")
            }
            replacements.add(now)
        }
        mintSingleFlight()
    }

    suspend fun markVetted() {
        _vetted = true
        persistVisitor()
    }

    suspend fun reset() {
        ensureLoaded()
        cachedVisitorId = null
        visitorFetchedAtMs = 0L
        _vetted = false
        holdUntilMs = 0L
        _onHoldFlow.value = false
        visitorMutex.withLock { replacements.clear() }
        persistVisitor()
        onHoldChanged?.invoke()
    }

    private fun noteStatus(code: Int, retryAfterHeader: String?) {
        if (code != 429) return
        val retrySecs = retryAfterHeader?.trim()?.toLongOrNull() ?: 300L
        val clamped = retrySecs.coerceIn(30L, 1800L)
        val until = System.currentTimeMillis() + clamped * 1000L
        if (until > holdUntilMs) {
            holdUntilMs = until
            _onHoldFlow.value = true
            onHoldChanged?.invoke()
        }
    }

    /**
     * Strict InnerTube `music.youtube.com` POST (`WEB_REMIX`), throwing
     * [OnlineHoldException] / [InnerTubeException] / [StreamUnavailableException].
     */
    suspend fun music(
        endpoint: String,
        body: Map<String, Any?>,
        useAccount: Boolean = true,
        automatic: Boolean = false,
    ): JsonObject = withContext(Dispatchers.IO) {
        val cfg = settingsRepository.settings.first()
        if (!BuildConfig.ENABLE_ONLINE_STREAMING || !cfg.onlineEnabled) {
            throw StreamUnavailableException("online music is turned off")
        }
        if (automatic && onHold) throw OnlineHoldException()
        val vd = visitorData()
        var retriedAuth = false
        var triedPlain = false

        while (true) {
            val lang = resolveLanguage()
            val gl = resolveCountry()
            val payload = linkedMapOf<String, Any?>(
                "context" to mapOf(
                    "client" to mapOf(
                        "clientName" to "WEB_REMIX",
                        "clientVersion" to InnerTubeClients.REMIX_VERSION,
                        "hl" to lang,
                        "gl" to gl,
                        "visitorData" to vd,
                    ),
                ),
            )
            payload.putAll(body)

            val authHeaders = if (useAccount) accountAuth.headers(cfg.useAccount) else emptyMap()
            val req = Request.Builder()
                .url("https://music.youtube.com/youtubei/v1/$endpoint?prettyPrint=false")
                .post(toJsonString(payload).toRequestBody(JSON_MEDIA))
                .header("User-Agent", InnerTubeClients.BROWSER_UA)
                .header("Origin", "https://music.youtube.com")
                .header("X-Goog-Visitor-Id", vd)
                .header("X-YouTube-Client-Name", "67")
                .header("X-YouTube-Client-Version", InnerTubeClients.REMIX_VERSION)
                .header("Accept-Language", "$lang-$gl,$lang;q=0.9,en;q=0.8")
                .apply {
                    for ((k, v) in authHeaders) header(k, v)
                }
                .build()

            val (code, retryAfter, respBody) = innerTubeHttp.newCall(req).execute().use { resp ->
                Triple(resp.code, resp.header("Retry-After"), resp.body?.string().orEmpty())
            }
            noteStatus(code, retryAfter)

            if (code == 401 && authHeaders.isNotEmpty() && !retriedAuth && accountAuth.recover()) {
                retriedAuth = true
                continue
            }

            if (code == 400 && !plainLocale && !triedPlain && respBody.contains("INVALID_ARGUMENT")) {
                triedPlain = true
                plainLocale = true
                continue
            }
            if (triedPlain && code != 200) {
                plainLocale = false
            }
            if (code != 200) {
                val snippet = if (respBody.length > 200) respBody.substring(0, 200) else respBody
                throw InnerTubeException("$endpoint (hl=$lang gl=$gl): $snippet", status = code)
            }
            return@withContext json.parseToJsonElement(respBody).jsonObject
        }
        @Suppress("UNREACHABLE_CODE")
        throw InnerTubeException("unreachable")
    }

    suspend fun musicPost(
        endpoint: String,
        payloadFields: Map<String, Any>,
        useAccount: Boolean = true,
        automatic: Boolean = false,
    ): JsonObject? = runCatching {
        music(endpoint, payloadFields, useAccount = useAccount, automatic = automatic)
    }.getOrNull()

    suspend fun player(
        videoId: String,
        client: PlayerClientIdentity,
        visitorData: String,
    ): Pair<Int, JsonObject?> = withContext(Dispatchers.IO) {
        val cfg = settingsRepository.settings.first()
        if (!BuildConfig.ENABLE_ONLINE_STREAMING || !cfg.onlineEnabled) {
            throw StreamUnavailableException("online music is turned off")
        }
        val gl = resolveCountry()
        val clientMap = buildMap<String, Any> {
            put("clientName", client.name)
            put("clientVersion", client.version)
            put("hl", "en")
            put("gl", gl)
            put("utcOffsetMinutes", 0)
            put("visitorData", visitorData)
            putAll(client.extraClientFields)
        }
        val body = buildMap<String, Any> {
            put("videoId", videoId)
            put("context", mapOf("client" to clientMap))
            put("contentCheckOk", true)
            put("racyCheckOk", true)
            if (client.sendsNonce) {
                put("contentPlaybackNonce", randomNonce(16))
                put("t", randomNonce(12))
                put("playbackContext", mapOf("contentPlaybackContext" to mapOf("signatureTimestamp" to 20100)))
            }
        }

        val req = Request.Builder()
            .url("https://youtubei.googleapis.com/youtubei/v1/player?key=${InnerTubeClients.API_KEY}&prettyPrint=false")
            .post(toJsonString(body).toRequestBody(JSON_MEDIA))
            .header("User-Agent", client.userAgent)
            .header("X-Goog-Api-Format-Version", "2")
            .header("X-YouTube-Client-Name", client.id)
            .header("X-YouTube-Client-Version", client.version)
            .header("Origin", "https://www.youtube.com")
            .header("X-Goog-Visitor-Id", visitorData)
            .build()

        val (status, retryAfter, rawBody) = innerTubeHttp.newCall(req).execute().use { resp ->
            Triple(resp.code, resp.header("Retry-After"), resp.body?.string().orEmpty())
        }
        noteStatus(status, retryAfter)
        val parsed = runCatching { json.parseToJsonElement(rawBody).jsonObject }.getOrNull()
        status to parsed
    }

    suspend fun playerPost(
        videoId: String,
        client: PlayerClientIdentity,
        visitorData: String?,
    ): JsonObject? {
        if (!BuildConfig.ENABLE_ONLINE_STREAMING) return null
        val vd = visitorData ?: getVisitorId() ?: return null
        return runCatching {
            val (status, obj) = player(videoId, client, vd)
            if (status in 200..299) obj else null
        }.getOrNull()
    }

    // ------------------------------------------------------------ Backwards-compatible convenience helpers

    suspend fun searchSongs(query: String): List<OnlineTrack> {
        val root = musicPost(
            "search",
            mapOf("query" to query, "params" to "EgWKAQIIAWoKEAkQBRAKEAMQBA%3D%3D"),
            useAccount = false,
        ) ?: return emptyList()
        return OnlineParsers.parseSongSearch(root).first
            .distinctBy { it.videoId }
            .map { it.toOnlineTrack() }
    }

    suspend fun fetchHomeShelves(): List<OnlineShelf> {
        val root = musicPost("browse", mapOf("browseId" to "FEmusic_home")) ?: return emptyList()
        return OnlineParsers.parseShelves(root)
    }

    suspend fun fetchRadioQueue(videoId: String): List<OnlineTrack> {
        val root = musicPost(
            "next",
            mapOf("videoId" to videoId, "playlistId" to "RDAMVM$videoId", "isAudioOnly" to true),
        ) ?: return emptyList()
        return OnlineParsers.parseRadio(root)
            .distinctBy { it.videoId }
            .map { it.toOnlineTrack() }
    }

    suspend fun fetchYtMusicLyrics(videoId: String): String? {
        val next = musicPost("next", mapOf("videoId" to videoId, "isAudioOnly" to true), automatic = true)
            ?: return null
        val browseId = OnlineParsers.parseLyricsBrowseId(next) ?: return null
        val browse = musicPost("browse", mapOf("browseId" to browseId), automatic = true) ?: return null
        return OnlineParsers.parseLyrics(browse)
    }

    suspend fun setLike(videoId: String, like: Boolean) {
        val endpoint = if (like) "like/like" else "like/removelike"
        musicPost(endpoint, mapOf("target" to mapOf("videoId" to videoId)))
    }

    suspend fun verifyAccount(): Pair<String?, String?>? {
        val root = musicPost("account/account_menu", emptyMap()) ?: return null
        val name = OnlineParsers.parseAccountName(root) ?: return null
        val photo = OnlineParsers.parseAccountPhoto(root)
        return name to photo
    }

    fun randomNonce(len: Int): String {
        val chars = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789-_"
        return buildString(len) {
            repeat(len) { append(chars[Random.nextInt(chars.length)]) }
        }
    }

    private fun toJsonString(value: Any?): String = toJsonElement(value).toString()

    private fun toJsonElement(value: Any?): JsonElement = when (value) {
        null -> JsonNull
        is JsonElement -> value
        is String -> JsonPrimitive(value)
        is Number -> JsonPrimitive(value)
        is Boolean -> JsonPrimitive(value)
        is Map<*, *> -> JsonObject(value.entries.associate { (k, v) -> k.toString() to toJsonElement(v) })
        is Iterable<*> -> JsonArray(value.map(::toJsonElement))
        is Array<*> -> JsonArray(value.map(::toJsonElement))
        else -> JsonPrimitive(value.toString())
    }

    companion object {
        private const val STORE_KEY = "online_visitor"
        private const val VISITOR_TTL_MS = 6L * 3_600_000L
        private const val TEN_MINUTES_MS = 10L * 60_000L
        private const val MAX_VISITOR_SWAPS_PER_10M = 4
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    }
}
