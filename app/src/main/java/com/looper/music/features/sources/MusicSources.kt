package com.looper.music.features.sources

import android.util.Base64
import com.looper.music.data.db.SongEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec
import kotlin.random.Random

typealias HealthOk = SourceHealth.Ok
typealias HealthUnreachable = SourceHealth.Unreachable
typealias HealthRejected = SourceHealth.Rejected
typealias LosslessRequest = StreamRequest.Lossless
typealias BestRequest = StreamRequest.Best
typealias CappedRequest = StreamRequest.Capped

enum class SourceKind(
    val needsServer: Boolean = false,
    val canServeLossless: Boolean = false,
) {
    Addon(needsServer = true, canServeLossless = true),
    Subsonic(needsServer = true, canServeLossless = true),
    Jellyfin(needsServer = true, canServeLossless = true),
    JioSaavn(needsServer = false, canServeLossless = false),
    Monochrome(needsServer = false, canServeLossless = true),
    Youtube(needsServer = false, canServeLossless = false),
}

enum class StreamTransport {
    PROGRESSIVE,
    HLS,
    DASH,
}

sealed interface SourceHealth {
    data class Ok(val message: String = "OK") : SourceHealth
    data class Unreachable(val reason: String) : SourceHealth
    data class Rejected(val reason: String) : SourceHealth
}

sealed interface StreamRequest {
    val tierKey: String

    data object Lossless : StreamRequest {
        override val tierKey: String = "lossless"
    }

    data object Best : StreamRequest {
        override val tierKey: String = "high"
    }

    data class Capped(val maxKbps: Int) : StreamRequest {
        override val tierKey: String
            get() = if (maxKbps <= 128) "low" else "high"
    }
}

data class MatchTarget(
    val title: String,
    val artist: String = "",
    val album: String? = null,
    val durationMs: Long? = null,
    val explicit: Boolean? = null,
) {
    companion object {
        fun fromSong(song: SongEntity): MatchTarget = MatchTarget(
            title = song.title,
            artist = song.artist.orEmpty(),
            album = song.album,
            durationMs = song.durationMs,
        )
    }
}

data class SourceTrack(
    val configId: String,
    val trackId: String,
    val title: String,
    val artist: String,
    val album: String? = null,
    val durationMs: Long = 0L,
    val artworkUrl: String? = null,
    val codec: String? = null,
    val sampleRateHz: Int? = null,
    val bitDepth: Int? = null,
    val bitrateKbps: Int? = null,
    val isrc: String? = null,
) {
    val compositePath: String get() = SourcePath.format(configId, trackId)

    fun toSongEntity(): SongEntity = SongEntity(
        path = compositePath,
        title = title,
        artist = artist.takeIf { it.isNotBlank() },
        album = album,
        durationMs = durationMs.takeIf { it > 0L },
        artPath = artworkUrl,
        dateAdded = System.currentTimeMillis(),
        bitrateKbps = bitrateKbps,
        sampleRateHz = sampleRateHz,
        codec = codec?.uppercase(),
    )
}

data class SourceStream(
    val url: String,
    val seekable: Boolean = true,
    val codec: String? = null,
    val bitrateKbps: Int? = null,
    val headers: Map<String, String> = emptyMap(),
    val format: StreamFormat = StreamFormat(codec = codec?.lowercase(), kbps = bitrateKbps),
    val durationSec: Int? = null,
    val configId: String? = null,
    val transport: StreamTransport = StreamTransport.PROGRESSIVE,
    val userAgent: String? = null,
    val loudnessDb: Double? = null,
)

@Serializable
data class AddonOption(
    val value: String,
    val label: String,
)

@Serializable
data class AddonSetting(
    val key: String,
    val type: String = "select",
    val defaultValue: String? = null,
    val options: List<AddonOption> = emptyList(),
)

@Serializable
data class AddonPolicy(
    val id: String? = null,
    val name: String? = null,
    val version: String? = null,
    val resources: List<String> = emptyList(),
    val settings: List<AddonSetting> = emptyList(),
    val allowDownloads: Boolean = true,
    val checkValidLossless: Boolean = false,
    val bitchordAuth: Boolean = false,
    val hasManifest: Boolean = true,
)

@Serializable
data class SourceConfig(
    val id: String,
    val name: String,
    val kind: SourceKind,
    val baseUrl: String = "",
    val username: String = "",
    val secret: String = "",
    val secretRef: String? = null,
    val enabled: Boolean = true,
    val pickedQuality: String? = null,
    val policy: AddonPolicy? = null,
) {
    val label: String get() = name
    val isYouTube: Boolean get() = id == YOUTUBE_ID || kind == SourceKind.Youtube
    val isBuiltIn: Boolean get() = id == YOUTUBE_ID || id == JIOSAAVN_ID || id == MONOCHROME_ID
    val canServeLossless: Boolean get() = kind.canServeLossless

    companion object {
        const val YOUTUBE_ID = "youtube"
        const val JIOSAAVN_ID = "jiosaavn"
        const val MONOCHROME_ID = "monochrome"

        val youtubeDefault = SourceConfig(
            id = YOUTUBE_ID,
            name = "YouTube Music",
            kind = SourceKind.Youtube,
            enabled = true,
        )

        val jiosaavnDefault = SourceConfig(
            id = JIOSAAVN_ID,
            name = "JioSaavn",
            kind = SourceKind.JioSaavn,
            enabled = false,
        )

        val monochromeDefault = SourceConfig(
            id = MONOCHROME_ID,
            name = "Monochrome",
            kind = SourceKind.Monochrome,
            enabled = false,
        )
    }
}

object SourcePath {
    const val PREFIX = "src:"

    fun format(configId: String, trackId: String): String = "$PREFIX$configId:$trackId"

    fun parse(path: String): Pair<String, String>? {
        if (!path.startsWith(PREFIX)) return null
        val rest = path.removePrefix(PREFIX)
        val idx = rest.indexOf(':')
        if (idx <= 0 || idx >= rest.length - 1) return null
        return rest.substring(0, idx) to rest.substring(idx + 1)
    }
}

interface MusicSource {
    val config: SourceConfig
    val configId: String get() = config.id
    val kind: SourceKind get() = config.kind
    val displayName: String get() = config.name

    suspend fun health(): SourceHealth
    suspend fun search(query: String, limit: Int = 25): List<SourceTrack>

    suspend fun search(
        query: String,
        limit: Int = 25,
        request: StreamRequest? = null,
        target: MatchTarget? = null,
    ): List<SourceTrack> = search(query, limit)

    suspend fun stream(trackId: String, request: StreamRequest): SourceStream?
}

/**
 * OpenSubsonic / Subsonic / Navidrome API client.
 */
class SubsonicSource(
    override val config: SourceConfig,
    private val http: OkHttpClient,
    private val json: Json,
) : MusicSource {
    private val base = config.baseUrl.trimEnd('/')

    private fun authParams(): Map<String, String> {
        val baseParams = mutableMapOf("v" to "1.16.1", "c" to "LooperMusic", "f" to "json")
        if (config.username.isBlank()) {
            baseParams["apiKey"] = config.secret
        } else {
            val salt = (1..12).map { "abcdefghijklmnopqrstuvwxyz0123456789"[Random.nextInt(36)] }.joinToString("")
            val token = md5Hex("${config.secret}$salt")
            baseParams["u"] = config.username
            baseParams["s"] = salt
            baseParams["t"] = token
        }
        return baseParams
    }

    private fun buildRestUrl(view: String, extra: Map<String, String> = emptyMap()): String {
        val b = "$base/rest/$view".toHttpUrl().newBuilder()
        authParams().forEach { (k, v) -> b.addQueryParameter(k, v) }
        extra.forEach { (k, v) -> b.addQueryParameter(k, v) }
        return b.build().toString()
    }

    override suspend fun health(): SourceHealth = withContext(Dispatchers.IO) {
        if (!UrlPolicy.validateEndpoint(base)) return@withContext SourceHealth.Rejected("Insecure or invalid URL")
        runCatching {
            http.newCall(Request.Builder().url(buildRestUrl("ping.view")).build()).execute().use { resp ->
                val body = resp.body?.string() ?: return@withContext SourceHealth.Unreachable("Empty response")
                val sub = json.parseToJsonElement(body).jsonObject["subsonic-response"]?.jsonObject
                    ?: return@withContext SourceHealth.Unreachable("Invalid Subsonic payload")
                val status = sub["status"]?.jsonPrimitive?.contentOrNull
                if (status == "ok") SourceHealth.Ok() else SourceHealth.Rejected(sub.toString())
            }
        }.getOrElse { SourceHealth.Unreachable(it.message ?: "Error") }
    }

    override suspend fun search(query: String, limit: Int): List<SourceTrack> = withContext(Dispatchers.IO) {
        if (!UrlPolicy.validateEndpoint(base)) return@withContext emptyList()
        val url = buildRestUrl(
            "search3.view",
            mapOf("query" to query, "songCount" to limit.toString(), "albumCount" to "0", "artistCount" to "0"),
        )
        val body = runCatching {
            http.newCall(Request.Builder().url(url).build()).execute().use { if (it.isSuccessful) it.body?.string() else null }
        }.getOrNull() ?: return@withContext emptyList()

        val songs = runCatching {
            json.parseToJsonElement(body).jsonObject["subsonic-response"]?.jsonObject
                ?.get("searchResult3")?.jsonObject?.get("song")?.jsonArray
        }.getOrNull() ?: return@withContext emptyList()

        songs.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val coverId = obj["coverArt"]?.jsonPrimitive?.contentOrNull
            SourceTrack(
                configId = config.id,
                trackId = id,
                title = obj["title"]?.jsonPrimitive?.contentOrNull ?: "Unknown",
                artist = obj["artist"]?.jsonPrimitive?.contentOrNull ?: "Unknown Artist",
                album = obj["album"]?.jsonPrimitive?.contentOrNull,
                durationMs = (obj["duration"]?.jsonPrimitive?.intOrNull ?: 0) * 1000L,
                artworkUrl = coverId?.let { buildRestUrl("getCoverArt.view", mapOf("id" to it, "size" to "500")) },
                codec = obj["suffix"]?.jsonPrimitive?.contentOrNull?.uppercase(),
                sampleRateHz = obj["samplingRate"]?.jsonPrimitive?.intOrNull,
                bitDepth = obj["bitDepth"]?.jsonPrimitive?.intOrNull,
                bitrateKbps = obj["bitRate"]?.jsonPrimitive?.intOrNull,
            )
        }
    }

    override suspend fun stream(trackId: String, request: StreamRequest): SourceStream? {
        if (!UrlPolicy.validateEndpoint(base)) return null
        val url = when (request) {
            is StreamRequest.Capped -> buildRestUrl(
                "stream.view",
                mapOf("id" to trackId, "format" to "opus", "maxBitRate" to request.maxKbps.toString()),
            )
            else -> buildRestUrl("stream.view", mapOf("id" to trackId, "format" to "raw"))
        }
        val fmt = when (request) {
            is StreamRequest.Capped -> StreamFormat(codec = "opus", kbps = request.maxKbps, verified = true)
            else -> StreamFormat(codec = "flac", verified = true)
        }
        return SourceStream(
            url = url,
            seekable = request !is StreamRequest.Capped,
            codec = fmt.codec,
            bitrateKbps = fmt.kbps,
            format = fmt,
        )
    }

    private fun md5Hex(s: String): String =
        MessageDigest.getInstance("MD5").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
}

/**
 * Jellyfin audio source client.
 */
class JellyfinSource(
    override val config: SourceConfig,
    private val http: OkHttpClient,
    private val json: Json,
) : MusicSource {
    private val base = config.baseUrl.trimEnd('/')
    private val embyAuth = "MediaBrowser Client=\"LooperMusic\", Device=\"Looper\", DeviceId=\"looper\", Version=\"1.0\""

    override suspend fun health(): SourceHealth = withContext(Dispatchers.IO) {
        if (!UrlPolicy.validateEndpoint(base)) return@withContext SourceHealth.Rejected("Insecure URL")
        val req = Request.Builder()
            .url("$base/System/Info")
            .header("X-Emby-Authorization", embyAuth)
            .header("X-Emby-Token", config.secret)
            .build()
        runCatching {
            http.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) SourceHealth.Ok() else SourceHealth.Rejected("HTTP ${resp.code}")
            }
        }.getOrElse { SourceHealth.Unreachable(it.message ?: "Error") }
    }

    override suspend fun search(query: String, limit: Int): List<SourceTrack> = withContext(Dispatchers.IO) {
        if (!UrlPolicy.validateEndpoint(base)) return@withContext emptyList()
        val url = "$base/Items".toHttpUrl().newBuilder()
            .addQueryParameter("searchTerm", query)
            .addQueryParameter("IncludeItemTypes", "Audio")
            .addQueryParameter("Recursive", "true")
            .addQueryParameter("Fields", "MediaSources")
            .addQueryParameter("Limit", limit.toString())
            .build()
        val req = Request.Builder()
            .url(url)
            .header("X-Emby-Authorization", embyAuth)
            .header("X-Emby-Token", config.secret)
            .build()
        val body = runCatching {
            http.newCall(req).execute().use { if (it.isSuccessful) it.body?.string() else null }
        }.getOrNull() ?: return@withContext emptyList()

        val items = runCatching { json.parseToJsonElement(body).jsonObject["Items"]?.jsonArray }.getOrNull()
            ?: return@withContext emptyList()

        items.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val id = obj["Id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val ticks = obj["RunTimeTicks"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L
            SourceTrack(
                configId = config.id,
                trackId = id,
                title = obj["Name"]?.jsonPrimitive?.contentOrNull ?: "Unknown",
                artist = (obj["Artists"] as? JsonArray)?.firstOrNull()?.jsonPrimitive?.contentOrNull ?: "Unknown Artist",
                album = obj["Album"]?.jsonPrimitive?.contentOrNull,
                durationMs = ticks / 10_000L,
                artworkUrl = "$base/Items/$id/Images/Primary?maxWidth=500",
            )
        }
    }

    override suspend fun stream(trackId: String, request: StreamRequest): SourceStream? {
        if (!UrlPolicy.validateEndpoint(base)) return null
        val url = when (request) {
            is StreamRequest.Capped ->
                "$base/Audio/$trackId/universal?AudioCodec=opus&MaxStreamingBitrate=${request.maxKbps * 1000}&api_key=${config.secret}"
            else -> "$base/Audio/$trackId/stream?static=true&api_key=${config.secret}"
        }
        val fmt = when (request) {
            is StreamRequest.Capped -> StreamFormat(codec = "opus", kbps = request.maxKbps, verified = true)
            else -> StreamFormat(codec = "flac", verified = true)
        }
        return SourceStream(
            url = url,
            seekable = request !is StreamRequest.Capped,
            codec = fmt.codec,
            bitrateKbps = fmt.kbps,
            format = fmt,
        )
    }
}

/**
 * BitChord-compatible HTTP addon source with [FlacProbe] binary verification.
 */
class AddonSource(
    override val config: SourceConfig,
    private val http: OkHttpClient,
    private val json: Json,
) : MusicSource {
    private val base = (config.secret.takeIf { it.isNotBlank() } ?: config.baseUrl).trimEnd('/')

    override suspend fun health(): SourceHealth = withContext(Dispatchers.IO) {
        if (config.policy?.bitchordAuth == true) {
            return@withContext SourceHealth.Rejected("Only works with the BitChord app")
        }
        if (!UrlPolicy.validateEndpoint(base)) return@withContext SourceHealth.Rejected("Invalid URL")
        val req = Request.Builder().url("$base/manifest.json").header("User-Agent", "LooperMusic/1.0").build()
        runCatching {
            http.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val body = resp.body?.string().orEmpty()
                    val obj = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
                    if (obj?.get("bitchordAuth")?.jsonPrimitive?.booleanOrNull == true) {
                        return@withContext SourceHealth.Rejected("Only works with the BitChord app")
                    }
                    val name = obj?.get("name")?.jsonPrimitive?.contentOrNull ?: config.name
                    val ver = obj?.get("version")?.jsonPrimitive?.contentOrNull
                    SourceHealth.Ok(if (!ver.isNullOrBlank()) "$name v$ver" else name)
                } else if (resp.code == 404) {
                    SourceHealth.Ok("No manifest · search works")
                } else {
                    SourceHealth.Rejected("HTTP ${resp.code}")
                }
            }
        }.getOrElse { SourceHealth.Unreachable(it.message ?: "Error") }
    }

    override suspend fun search(query: String, limit: Int): List<SourceTrack> = withContext(Dispatchers.IO) {
        if (config.policy?.bitchordAuth == true) return@withContext emptyList()
        if (!UrlPolicy.validateEndpoint(base)) return@withContext emptyList()
        val url = "$base/search".toHttpUrl().newBuilder()
            .addQueryParameter("q", query)
            .addQueryParameter("atmos", "off")
            .build()
        val req = Request.Builder().url(url).header("User-Agent", "LooperMusic/1.0").build()
        val body = runCatching {
            http.newCall(req).execute().use { if (it.isSuccessful) it.body?.string() else null }
        }.getOrNull() ?: return@withContext emptyList()
        val tracks = runCatching { json.parseToJsonElement(body).jsonObject["tracks"]?.jsonArray }.getOrNull()
            ?: return@withContext emptyList()
        tracks.take(limit).mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            SourceTrack(
                configId = config.id,
                trackId = id,
                title = obj["title"]?.jsonPrimitive?.contentOrNull ?: "Unknown",
                artist = obj["artist"]?.jsonPrimitive?.contentOrNull ?: "Unknown Artist",
                album = obj["album"]?.jsonPrimitive?.contentOrNull,
                durationMs = (obj["duration"]?.jsonPrimitive?.intOrNull ?: 0) * 1000L,
                artworkUrl = obj["artworkURL"]?.jsonPrimitive?.contentOrNull,
                codec = obj["format"]?.jsonPrimitive?.contentOrNull,
                isrc = obj["isrc"]?.jsonPrimitive?.contentOrNull,
            )
        }
    }

    override suspend fun stream(trackId: String, request: StreamRequest): SourceStream? = withContext(Dispatchers.IO) {
        if (config.policy?.bitchordAuth == true) return@withContext null
        if (!UrlPolicy.validateEndpoint(base)) return@withContext null
        val qualityParam = when (request) {
            is StreamRequest.Lossless -> config.pickedQuality ?: "lossless"
            is StreamRequest.Best -> "high"
            is StreamRequest.Capped -> "low"
        }
        val url = "$base/stream/$trackId".toHttpUrl().newBuilder()
            .addQueryParameter("atmos", "off")
            .addQueryParameter("quality", qualityParam)
            .build()
        val body = runCatching {
            http.newCall(Request.Builder().url(url).header("User-Agent", "LooperMusic/1.0").build()).execute().use {
                if (it.isSuccessful) it.body?.string() else null
            }
        }.getOrNull() ?: return@withContext null
        val obj = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return@withContext null
        if (obj["encrypted"]?.jsonPrimitive?.booleanOrNull == true) return@withContext null
        if (obj["isAtmos"]?.jsonPrimitive?.booleanOrNull == true) return@withContext null
        val streamUrl = obj["url"]?.jsonPrimitive?.contentOrNull ?: return@withContext null
        if (!UrlPolicy.validateEndpoint(streamUrl)) return@withContext null

        var format = StreamFormat(
            codec = obj["codec"]?.jsonPrimitive?.contentOrNull?.lowercase(),
            kbps = obj["bitrate"]?.jsonPrimitive?.intOrNull,
            sampleRateHz = obj["sampleRate"]?.jsonPrimitive?.intOrNull,
            bitDepth = obj["bitDepth"]?.jsonPrimitive?.intOrNull,
        )
        var transport = StreamTransport.PROGRESSIVE
        var seekable = true

        if (request is StreamRequest.Lossless) {
            val probe = FlacProbe.probe(streamUrl, http = http, claimed = format)
            if (probe.rejected) return@withContext null
            format = probe.format
            transport = probe.transport
            seekable = probe.seekable
        }

        SourceStream(
            url = streamUrl,
            seekable = seekable,
            codec = format.codec,
            bitrateKbps = format.kbps,
            format = format,
            transport = transport,
        )
    }
}

/**
 * JioSaavn built-in source (DES-ECB `'38346591'` / PKCS5 decrypted CDN URLs, `_96`/`_160`/`_320`,
 * and MP4 `ftyp` Range probe).
 */
class JioSaavnSource(
    override val config: SourceConfig,
    private val http: OkHttpClient,
    private val json: Json,
) : MusicSource {
    private val cdnVariantRegex = Regex("""_(?:12|48|96|160|320)(?=\.(?:mp4|aac|mp3)$)""")
    private val primarySplitRegex = Regex("""\s*(?:,|&| x | feat\.? | ft\.? )\s*""", RegexOption.IGNORE_CASE)

    override suspend fun health(): SourceHealth = withContext(Dispatchers.IO) {
        val rows = search("test", limit = 1)
        if (rows.isEmpty()) SourceHealth.Unreachable("no results")
        else SourceHealth.Ok("320 kbps AAC")
    }

    override suspend fun search(query: String, limit: Int): List<SourceTrack> = searchInternal(query, limit)

    override suspend fun search(
        query: String,
        limit: Int,
        request: StreamRequest?,
        target: MatchTarget?,
    ): List<SourceTrack> {
        var rows = searchInternal(query, limit)
        if (rows.isEmpty() && target != null && target.artist.isNotBlank()) {
            val primary = target.artist.split(primarySplitRegex).firstOrNull()?.trim().orEmpty()
            if (primary.isNotEmpty() && primary != target.artist) {
                rows = searchInternal("$primary ${target.title}", limit)
            }
        }
        return rows
    }

    private suspend fun searchInternal(query: String, limit: Int): List<SourceTrack> = withContext(Dispatchers.IO) {
        val url = "https://www.jiosaavn.com/api.php".toHttpUrl().newBuilder()
            .addQueryParameter("__call", "search.getResults")
            .addQueryParameter("_format", "json")
            .addQueryParameter("_marker", "0")
            .addQueryParameter("ctx", "web6dot0")
            .addQueryParameter("p", "1")
            .addQueryParameter("n", limit.coerceIn(1, 20).toString())
            .addQueryParameter("q", query)
            .build()
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("Referer", "https://www.jiosaavn.com/")
            .build()
        val body = runCatching {
            http.newCall(req).execute().use { if (it.isSuccessful) it.body?.string() else null }
        }.getOrNull() ?: return@withContext emptyList()
        val results = runCatching { json.parseToJsonElement(body).jsonObject["results"]?.jsonArray }.getOrNull()
            ?: return@withContext emptyList()

        results.take(limit).mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val more = obj["more_info"] as? JsonObject
            val enc = more?.get("encrypted_media_url")?.jsonPrimitive?.contentOrNull
                ?: obj["encrypted_media_url"]?.jsonPrimitive?.contentOrNull
                ?: return@mapNotNull null
            val has320 = more?.get("320kbps")?.jsonPrimitive?.contentOrNull == "true" ||
                obj["320kbps"]?.jsonPrimitive?.contentOrNull == "true"
            val title = decodeHtml(obj["song"]?.jsonPrimitive?.contentOrNull ?: obj["title"]?.jsonPrimitive?.contentOrNull)
                ?: "Unknown"
            val artist = decodeHtml(
                obj["primary_artists"]?.jsonPrimitive?.contentOrNull
                    ?: obj["singers"]?.jsonPrimitive?.contentOrNull
                    ?: obj["subtitle"]?.jsonPrimitive?.contentOrNull,
            ) ?: "JioSaavn"
            SourceTrack(
                configId = config.id,
                trackId = "$id|$enc|${if (has320) "320" else "160"}",
                title = title,
                artist = artist,
                album = decodeHtml(more?.get("album")?.jsonPrimitive?.contentOrNull ?: obj["album"]?.jsonPrimitive?.contentOrNull),
                durationMs = (more?.get("duration")?.jsonPrimitive?.contentOrNull?.toLongOrNull()
                    ?: obj["duration"]?.jsonPrimitive?.contentOrNull?.toLongOrNull()
                    ?: 0L) * 1000L,
                artworkUrl = obj["image"]?.jsonPrimitive?.contentOrNull?.replace("150x150", "500x500"),
                codec = "AAC",
                sampleRateHz = 44_100,
                bitrateKbps = if (has320) 320 else 160,
            )
        }
    }

    override suspend fun stream(trackId: String, request: StreamRequest): SourceStream? = withContext(Dispatchers.IO) {
        val parts = trackId.split('|')
        val enc = parts.getOrNull(1)?.takeIf { it.isNotEmpty() } ?: return@withContext null
        val has320 = parts.getOrNull(2) != "160"
        val decrypted = decryptDesUrl(enc) ?: return@withContext null

        var kbps = when (request) {
            is StreamRequest.Lossless, is StreamRequest.Best -> 320
            is StreamRequest.Capped -> when {
                request.maxKbps >= 320 -> 320
                request.maxKbps >= 160 -> 160
                else -> 96
            }
        }
        if (kbps == 320 && !has320) kbps = 160

        val parsed = decrypted.toHttpUrlOrNull() ?: return@withContext null
        if (parsed.scheme != "https" || parsed.host != "aac.saavncdn.com") return@withContext null
        if (!cdnVariantRegex.containsMatchIn(decrypted)) return@withContext null
        val finalUrl = decrypted.replaceFirst(cdnVariantRegex, "_$kbps")
        if (!isPlayableMp4(finalUrl)) return@withContext null

        SourceStream(
            url = finalUrl,
            codec = "aac",
            bitrateKbps = kbps,
            format = StreamFormat(
                codec = "aac",
                kbps = kbps,
                sampleRateHz = 44_100,
                channels = 2,
                verified = true,
            ),
        )
    }

    private fun isPlayableMp4(url: String): Boolean = runCatching {
        val req = Request.Builder().url(url).header("Range", "bytes=0-4095").build()
        http.newCall(req).execute().use { resp ->
            if (resp.code != 206) return@use false
            val cr = resp.header("Content-Range")?.lowercase().orEmpty()
            if (!cr.startsWith("bytes 0-")) return@use false
            val stream = resp.body?.byteStream() ?: return@use false
            val head = ByteArray(8)
            var read = 0
            while (read < 8) {
                val n = stream.read(head, read, 8 - read)
                if (n <= 0) break
                read += n
            }
            read >= 8 && String(head, 4, 4, Charsets.US_ASCII) == "ftyp"
        }
    }.getOrDefault(false)

    private fun decryptDesUrl(encryptedBase64: String): String? = runCatching {
        val raw = Base64.decode(encryptedBase64, Base64.DEFAULT)
        val cipher = Cipher.getInstance("DES/ECB/PKCS5Padding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec("38346591".toByteArray(Charsets.US_ASCII), "DES"))
        String(cipher.doFinal(raw), Charsets.UTF_8)
    }.getOrNull()

    private fun decodeHtml(s: String?): String? = s
        ?.replace("&quot;", "\"")
        ?.replace("&amp;", "&")
        ?.replace("&#039;", "'")
        ?.replace("&lt;", "<")
        ?.replace("&gt;", ">")
        ?.trim()
        ?.takeIf { it.isNotEmpty() }
}
