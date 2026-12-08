package com.looper.music.playback.lyrics

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

/**
 * ISRC lookup on MusicBrainz (`/ws/2/recording`), used when a local or online
 * track lacks an embedded ISRC tag so ISRC-keyed lyrics services (lrc.red,
 * Lyricify, etc.) can still match the exact recording.
 *
 * Enforces MusicBrainz's 1 req/sec rule across concurrent callers and a
 * descriptive User-Agent header.
 */
@Singleton
class MusicBrainzIsrc @Inject constructor(
    private val http: OkHttpClient,
    private val json: Json,
) {
    private val rateMutex = Mutex()
    private var lastRequestAtMs = 0L

    suspend fun find(
        title: String,
        artists: List<String>,
        durationSeconds: Int = 0,
    ): List<String> = withContext(Dispatchers.IO) {
        val cleanTitle = LyricsQuery.cleanTitle(title)
        val titleKey = LyricsQuery.key(cleanTitle)
        if (titleKey.isEmpty()) return@withContext emptyList()

        val names = (if (artists.size > 1) artists.drop(1) else artists)
            .map { it.trim() }
            .filter {
                it.isNotEmpty() &&
                    !it.equals("unknown artist", ignoreCase = true) &&
                    !it.equals("unknown", ignoreCase = true)
            }
        if (names.isEmpty()) return@withContext emptyList()

        val clauses = mutableListOf(
            "recording:\"${escapeLucene(cleanTitle)}\"",
            "(${names.joinToString(" OR ") { "artist:\"${escapeLucene(it)}\"" }})",
        )
        if (durationSeconds > 0) {
            val lo = ((durationSeconds - MAX_DURATION_DRIFT_SEC).coerceAtLeast(0)) * 1000
            val hi = (durationSeconds + MAX_DURATION_DRIFT_SEC) * 1000
            clauses += "dur:[$lo TO $hi]"
        }

        val url = ENDPOINT.toHttpUrl().newBuilder()
            .addQueryParameter("query", clauses.joinToString(" AND "))
            .addQueryParameter("fmt", "json")
            .addQueryParameter("limit", "10")
            .build()

        val body = throttledGet(url.toString()) ?: return@withContext emptyList()
        val recordings = runCatching {
            json.parseToJsonElement(body).jsonObject["recordings"]?.jsonArray
        }.getOrNull() ?: return@withContext emptyList()

        val artistKeys = names.map(LyricsQuery::key).filter { it.isNotEmpty() }.toSet()
        val found = linkedSetOf<String>()

        for (el in recordings) {
            val rec = el as? JsonObject ?: continue
            val isrcs = rec["isrcs"] as? JsonArray ?: continue
            if (isrcs.isEmpty()) continue

            val recTitle = rec["title"]?.jsonPrimitive?.contentOrNull ?: continue
            if (LyricsQuery.key(recTitle) != titleKey) continue

            val lengthMs = rec["length"]?.jsonPrimitive?.doubleOrNull
            if (durationSeconds > 0 && lengthMs != null) {
                if (abs(lengthMs / 1000.0 - durationSeconds) > MAX_DURATION_DRIFT_SEC) {
                    continue
                }
            }

            val credits = rec["artist-credit"] as? JsonArray
            val credited = credits?.any { credit ->
                val obj = credit as? JsonObject ?: return@any false
                val creditName = obj["name"]?.jsonPrimitive?.contentOrNull
                    ?: (obj["artist"] as? JsonObject)?.get("name")?.jsonPrimitive?.contentOrNull
                    ?: return@any false
                LyricsQuery.key(creditName) in artistKeys
            } == true

            if (credited) {
                for (isrcEl in isrcs) {
                    val code = isrcEl.jsonPrimitive.contentOrNull?.trim()
                    if (!code.isNullOrEmpty()) found += code
                }
            }
        }
        found.toList()
    }

    private suspend fun throttledGet(url: String): String? {
        rateMutex.withLock {
            val wait = MIN_GAP_MS - (System.currentTimeMillis() - lastRequestAtMs)
            if (wait > 0L) delay(wait)
            lastRequestAtMs = System.currentTimeMillis()
        }
        val client = http.newBuilder().callTimeout(6_000L, TimeUnit.MILLISECONDS).build()
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json")
            .build()
        return runCatching {
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) resp.body?.string() else null
            }
        }.getOrNull()
    }

    private fun escapeLucene(s: String): String =
        s.replace("\\", "\\\\").replace("\"", "\\\"")

    companion object {
        private const val ENDPOINT = "https://musicbrainz.org/ws/2/recording"
        private const val MAX_DURATION_DRIFT_SEC = 4
        private const val MIN_GAP_MS = 1_100L
        private const val USER_AGENT = "LooperPlayer (https://github.com/devvlooper/LooperMusic)"
    }
}
