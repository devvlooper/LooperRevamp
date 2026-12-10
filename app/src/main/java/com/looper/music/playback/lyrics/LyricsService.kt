package com.looper.music.playback.lyrics

import com.looper.music.playback.LrcParser
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonPrimitive
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

data class LyricsResponse(
    val lyrics: String? = null,
    val instrumental: Boolean? = null,
    val plainLyrics: String? = null,
    val syncedLyrics: String? = null,
) {
    companion object {
        fun fromJson(json: JsonObject): LyricsResponse = LyricsResponse(
            lyrics = json["lyrics"]?.jsonPrimitive?.contentOrNull,
            instrumental = json["instrumental"]?.jsonPrimitive?.booleanOrNull,
            plainLyrics = json["plainLyrics"]?.jsonPrimitive?.contentOrNull,
            syncedLyrics = json["syncedLyrics"]?.jsonPrimitive?.contentOrNull,
        )
    }
}

@Singleton
class LyricsService @Inject constructor(
    private val lyricsFetcher: LyricsFetcher,
) {
    suspend fun getLyrics(
        trackName: String,
        artistName: String,
        albumName: String,
        durationSeconds: Int,
        provider: String = "LRCLIB",
        videoId: String? = null,
        isrc: String? = null,
    ): LyricsResponse? {
        val res = lyricsFetcher.fetchFromProvider(
            providerId = provider,
            title = trackName,
            artist = artistName,
            album = albumName,
            durationSeconds = durationSeconds,
            videoId = videoId,
            isrc = isrc,
            networkAllowed = true,
        )
        val raw = res.lrc ?: return null
        val clean = LrcParser.stripSourceTag(raw) ?: raw
        return if (LrcParser.isTimed(clean)) {
            LyricsResponse(syncedLyrics = clean)
        } else {
            LyricsResponse(plainLyrics = clean)
        }
    }

    companion object {
        const val LRCLIB_BASE_URL = "https://lrclib.net/api"

        /** Seconds a recording may differ from the song and keep its timings. */
        const val LENGTH_TOLERANCE = 3

        /**
         * LRCLIB search results for a song of [durationSeconds]: a result of
         * the same length, else only untimed text. A recording of another
         * length (an edit, an intro, a slowed upload) drifts against timings.
         */
        fun pickLrcLibResult(results: List<JsonObject>, durationSeconds: Int): LyricsResponse? {
            if (results.isEmpty()) return null
            fun synced(r: JsonObject): Boolean =
                !r["syncedLyrics"]?.jsonPrimitive?.contentOrNull.isNullOrEmpty()

            if (durationSeconds <= 0) {
                val chosen = results.firstOrNull(::synced) ?: results.first()
                return LyricsResponse.fromJson(chosen)
            }

            val sameLength = results.filter { r ->
                val d = r["duration"]?.jsonPrimitive?.doubleOrNull
                d != null && abs(d - durationSeconds) <= LENGTH_TOLERANCE
            }
            if (sameLength.isNotEmpty()) {
                val chosen = sameLength.firstOrNull(::synced) ?: sameLength.first()
                return LyricsResponse.fromJson(chosen)
            }

            for (r in results) {
                val plain = r["plainLyrics"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val text = if (plain.isNotEmpty()) {
                    plain
                } else if (synced(r)) {
                    LrcParser.plainText(r["syncedLyrics"]?.jsonPrimitive?.contentOrNull)
                } else {
                    ""
                }
                if (text.isNotEmpty()) return LyricsResponse(plainLyrics = text)
            }
            return null
        }
    }
}
