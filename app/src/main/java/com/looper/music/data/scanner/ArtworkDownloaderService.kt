package com.looper.music.data.scanner

import android.content.Context
import android.util.Log
import com.looper.music.data.db.SongEntity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Fetches missing album artwork from the iTunes Search API and caches
 * upgraded 600x600 JPEG covers under `<filesDir>/album_art/`.
 */
@Singleton
class ArtworkDownloaderService @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient,
    private val json: Json,
) {
    private val artDir: File by lazy {
        File(context.filesDir, "album_art").apply { mkdirs() }
    }

    suspend fun downloadArtworkForSong(song: SongEntity): String? =
        downloadArtwork(
            album = song.album,
            artist = song.artist,
            title = song.title,
        )

    suspend fun downloadArtwork(
        album: String?,
        artist: String?,
        title: String,
    ): String? = withContext(Dispatchers.IO) {
        val cleanTitle = cleanQueryTitle(title) ?: return@withContext null
        val cleanArtist = artist?.trim()?.takeIf {
            it.isNotEmpty() &&
                !it.equals("unknown artist", ignoreCase = true) &&
                !it.equals("unknown", ignoreCase = true) &&
                !it.equals("<unknown>", ignoreCase = true)
        }
        val cleanAlbum = album?.trim()?.takeIf {
            it.isNotEmpty() &&
                !it.equals("unknown album", ignoreCase = true) &&
                !it.equals("unknown", ignoreCase = true) &&
                !it.equals("<unknown>", ignoreCase = true)
        }

        val albumTerm = when {
            cleanAlbum != null && cleanArtist != null -> "$cleanArtist $cleanAlbum"
            cleanAlbum != null -> cleanAlbum
            cleanArtist != null -> "$cleanArtist $cleanTitle"
            else -> cleanTitle
        }

        val imageUrl = searchItunesArtworkUrl(term = albumTerm, entity = "album")
            ?: run {
                val trackTerm = if (cleanArtist != null) "$cleanArtist $cleanTitle" else cleanTitle
                searchItunesArtworkUrl(term = trackTerm, entity = "song")
            }
            ?: return@withContext null

        val highResUrl = imageUrl
            .replace("100x100bb", "600x600bb")
            .replace("100x100", "600x600")

        downloadAndCache(cleanAlbum ?: cleanTitle, highResUrl)
    }

    private fun cleanQueryTitle(title: String): String? {
        val lower = title.trim().lowercase()
        if (lower.isEmpty() || lower == "track" || GENERIC_TRACK_REGEX.matches(lower)) {
            return null
        }
        val cleaned = title
            .replace(JUNK_SUFFIX_REGEX, "")
            .replace('_', ' ')
            .replace('-', ' ')
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
        return cleaned.takeIf { it.isNotEmpty() }
    }

    private fun searchItunesArtworkUrl(term: String, entity: String): String? {
        return runCatching {
            val url = ITUNES_SEARCH_URL.toHttpUrl().newBuilder()
                .addQueryParameter("term", term)
                .addQueryParameter("entity", entity)
                .addQueryParameter("limit", "5")
                .build()

            val client = okHttpClient.newBuilder()
                .callTimeout(8, TimeUnit.SECONDS)
                .build()
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/json")
                .build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string() ?: return@use null
                val root = json.parseToJsonElement(body).jsonObject
                val results = root["results"]?.jsonArray ?: return@use null
                for (item in results) {
                    val obj = item.jsonObject
                    val art = obj["artworkUrl100"]?.jsonPrimitive?.contentOrNull
                        ?: obj["artworkUrl60"]?.jsonPrimitive?.contentOrNull
                    if (!art.isNullOrBlank()) return@use art
                }
                null
            }
        }.onFailure { e ->
            Log.d(TAG, "iTunes artwork search failed for term=$term: ${e.message}")
        }.getOrNull()
    }

    private fun downloadAndCache(albumLabel: String, imageUrl: String): String? {
        val safeAlbum = albumLabel
            .replace(Regex("""[^\w\s]+"""), "")
            .trim()
            .replace(Regex("""\s+"""), "_")
            .take(40)
            .ifEmpty { "album" }
        val hash = sha1Short(imageUrl)
        val target = File(artDir, "${safeAlbum}_$hash.jpg")
        if (target.exists() && target.length() > 0L) {
            return target.absolutePath
        }

        return runCatching {
            val client = okHttpClient.newBuilder()
                .callTimeout(15, TimeUnit.SECONDS)
                .build()
            val req = Request.Builder()
                .url(imageUrl)
                .header("User-Agent", USER_AGENT)
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val bytes = resp.body?.bytes() ?: return@use null
                if (bytes.isEmpty()) return@use null
                target.writeBytes(bytes)
                target.absolutePath
            }
        }.onFailure { e ->
            Log.d(TAG, "iTunes artwork download failed for $imageUrl: ${e.message}")
        }.getOrNull()
    }

    private fun sha1Short(input: String): String =
        MessageDigest.getInstance("SHA-1")
            .digest(input.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
            .take(12)

    companion object {
        private const val TAG = "ArtworkDownloader"
        private const val ITUNES_SEARCH_URL = "https://itunes.apple.com/search"
        private const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"

        private val GENERIC_TRACK_REGEX = Regex("""^track\s*\d+$""")
        private val JUNK_SUFFIX_REGEX = Regex(
            """\s*[(\[][^)\]]*(video|audio|lyrics|official|hq|hd|remastered|feat\.|ft\.)[^)\]]*[)\]]""",
            RegexOption.IGNORE_CASE,
        )
        private val MULTI_SPACE_REGEX = Regex("""\s+""")
    }
}
