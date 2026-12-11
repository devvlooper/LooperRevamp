package com.looper.music.features.sources

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

data class MonochromeTrack(
    val id: String,
    val title: String,
    val artist: String,
    val album: String? = null,
    val durationMs: Long = 0L,
    val artUrl: String? = null,
    val isrc: String? = null,
) {
    val durationSec: Int?
        get() = if (durationMs > 0L) (durationMs / 1000.0).roundToInt() else null
}

/**
 * Monochrome public FLAC search & streaming client (`https://tracks.monochrome.st`,
 * 2-minute cooldown on 429/503, [FlacProbe] verification).
 */
typealias MonochromeApi = MonochromeSource

class MonochromeSource(
    override val config: SourceConfig = SourceConfig.monochromeDefault,
    private val http: OkHttpClient,
    private val json: Json,
    baseUrl: String = DEFAULT_BASE_URL,
) : MusicSource {
    private val base = baseUrl.trimEnd('/')
    private val tracks = LinkedHashMap<String, MonochromeTrack>(256, 0.75f, true)

    @Volatile
    private var quietUntilMs: Long = 0L

    private val isRateLimited: Boolean
        get() = System.currentTimeMillis() < quietUntilMs

    private val monoHttp: OkHttpClient by lazy {
        http.newBuilder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .build()
    }

    private fun searchUrl(query: String, limit: Int): String =
        "$base/search/tracks".toHttpUrl().newBuilder()
            .addQueryParameter("q", query)
            .addQueryParameter("limit", limit.coerceIn(1, 25).toString())
            .build()
            .toString()

    private fun streamUrl(trackId: String): String =
        "$base/track/${URLEncoder.encode(trackId, "UTF-8")}"

    override suspend fun health(): SourceHealth = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url(searchUrl("test", 1))
                .header("Accept", "application/json")
                .header("User-Agent", USER_AGENT)
                .build()
            monoHttp.newCall(req).execute().use { resp ->
                if (resp.code == 429 || resp.code == 503) {
                    quietUntilMs = System.currentTimeMillis() + RATE_LIMIT_COOLDOWN_MS
                }
                if (resp.isSuccessful) SourceHealth.Ok("Lossless FLAC")
                else SourceHealth.Unreachable("Monochrome HTTP ${resp.code}")
            }
        }.getOrElse { SourceHealth.Unreachable(it.message ?: "Error") }
    }

    override suspend fun search(query: String, limit: Int): List<SourceTrack> =
        search(query, limit, request = null, target = null)

    override suspend fun search(
        query: String,
        limit: Int,
        request: StreamRequest?,
        target: MatchTarget?,
    ): List<SourceTrack> = withContext(Dispatchers.IO) {
        var rows = fetchSearch(query, limit)
        if (rows.isEmpty() && target != null && target.artist.isNotBlank()) {
            val primary = target.artist
                .split(Regex("""\s*(?:,|&| x | feat\.? | ft\.? )\s*""", RegexOption.IGNORE_CASE))
                .firstOrNull()
                ?.trim()
                .orEmpty()
            if (primary.isNotEmpty() && primary != target.artist) {
                rows = fetchSearch("$primary ${target.title}", limit)
            }
        }
        synchronized(tracks) {
            for (r in rows) {
                tracks[r.id] = r
                if (tracks.size > 256) {
                    val firstKey = tracks.keys.firstOrNull()
                    if (firstKey != null) tracks.remove(firstKey)
                }
            }
        }
        rows.map { r ->
            SourceTrack(
                configId = config.id,
                trackId = r.id,
                title = r.title,
                artist = r.artist,
                album = r.album,
                durationMs = r.durationMs,
                artworkUrl = r.artUrl,
                codec = "FLAC",
                isrc = r.isrc,
            )
        }
    }

    private fun fetchSearch(query: String, limit: Int): List<MonochromeTrack> {
        if (isRateLimited) return emptyList()
        val req = Request.Builder()
            .url(searchUrl(query, limit))
            .header("Accept", "application/json")
            .header("User-Agent", USER_AGENT)
            .build()
        return runCatching {
            monoHttp.newCall(req).execute().use { resp ->
                if (resp.code == 429 || resp.code == 503) {
                    quietUntilMs = System.currentTimeMillis() + RATE_LIMIT_COOLDOWN_MS
                    return emptyList()
                }
                if (!resp.isSuccessful) return emptyList()
                val body = resp.body?.string() ?: return emptyList()
                val list = json.parseToJsonElement(body).jsonObject["tracks"]?.jsonArray ?: return emptyList()
                list.mapNotNull { el -> (el as? JsonObject)?.let(::parseTrack) }
            }
        }.getOrDefault(emptyList())
    }

    private fun parseTrack(raw: JsonObject): MonochromeTrack? {
        if (raw["playable"]?.jsonPrimitive?.booleanOrNull == false) return null
        val id = (raw["trackId"] ?: raw["id"])?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val title = raw["title"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        if (id.isEmpty() || title.isEmpty()) return null

        val artist = readArtists(raw)
        val album = (raw["album"] ?: raw["releaseName"])?.jsonPrimitive?.contentOrNull?.trim()
            ?.takeIf { it.isNotEmpty() }

        var durationMs = 0L
        val rawDur = raw["duration"]?.jsonPrimitive
        val numDur = rawDur?.doubleOrNull ?: rawDur?.contentOrNull?.toDoubleOrNull()
        if (numDur != null && numDur > 0.0) {
            durationMs = if (numDur < 3600.0) (numDur * 1000.0).roundToInt().toLong() else numDur.roundToInt().toLong()
        }

        val artUrl = (raw["artwork"] ?: raw["artworkURL"])?.jsonPrimitive?.contentOrNull?.trim()
            ?.takeIf { it.startsWith("https://") }
        val isrc = raw["isrc"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }

        return MonochromeTrack(
            id = id,
            title = title,
            artist = artist,
            album = album,
            durationMs = durationMs,
            artUrl = artUrl,
            isrc = isrc,
        )
    }

    private fun readArtists(raw: JsonObject): String {
        (raw["artistNames"] as? JsonArray)?.let { names ->
            val joined = names.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim() }
                .filter { it.isNotEmpty() }
                .joinToString(", ")
            if (joined.isNotEmpty()) return joined
        }
        (raw["artists"] as? JsonArray)?.let { artists ->
            val joined = artists.mapNotNull { el ->
                when (el) {
                    is JsonObject -> el["name"]?.jsonPrimitive?.contentOrNull?.trim()
                    is JsonPrimitive -> el.contentOrNull?.trim()
                    else -> null
                }
            }.filter { it.isNotEmpty() }.joinToString(", ")
            if (joined.isNotEmpty()) return joined
        }
        return raw["artist"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
    }

    override suspend fun stream(trackId: String, request: StreamRequest): SourceStream? {
        if (isRateLimited) return null
        if (request is StreamRequest.Capped) return null

        val url = streamUrl(trackId)
        val probe = FlacProbe.probe(
            url = url,
            http = monoHttp,
            headers = mapOf("User-Agent" to USER_AGENT),
            claimed = StreamFormat(codec = "flac"),
        )
        if (probe.rejected) return null
        if (request is StreamRequest.Lossless && probe.format.isLossless != true) return null

        val remembered = synchronized(tracks) { tracks[trackId] }
        return SourceStream(
            url = url,
            seekable = probe.seekable,
            codec = probe.format.codec,
            bitrateKbps = probe.format.kbps,
            format = probe.format,
            durationSec = remembered?.durationSec,
            userAgent = USER_AGENT,
        )
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://tracks.monochrome.st"
        private const val RATE_LIMIT_COOLDOWN_MS = 2L * 60_000L
        private const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36"
    }
}
