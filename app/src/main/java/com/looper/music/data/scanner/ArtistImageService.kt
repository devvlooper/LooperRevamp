package com.looper.music.data.scanner

import android.content.Context
import android.util.Log
import com.looper.music.data.db.ArtistDao
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
 * Fetches artist portraits from Deezer Search API (`https://api.deezer.com/search/artist`),
 * filters out Deezer's blank silhouette placeholders, caches to
 * `<filesDir>/artist_images/<name>_<hash>.jpg`, and respects `artistImageLocked`.
 */
@Singleton
class ArtistImageService @Inject constructor(
    @ApplicationContext private val context: Context,
    private val artistDao: ArtistDao,
    private val okHttpClient: OkHttpClient,
    private val json: Json,
) {
    private val enrichMutex = Mutex()

    private val artistDir: File by lazy {
        File(context.filesDir, "artist_images").apply { mkdirs() }
    }

    /**
     * Fetches portraits for all unlocked artists missing a valid portrait.
     * Throttles 2000ms per artist to respect Deezer API rate limits.
     */
    suspend fun enrichMissingArtists() = withContext(Dispatchers.IO) {
        if (!enrichMutex.tryLock()) return@withContext
        try {
            val allArtists = artistDao.getAll()

            // Clean up any previously saved Deezer silhouette placeholders (if unlocked).
            for (artist in allArtists) {
                val existingPath = artist.artistImageUrl
                if (existingPath.isNullOrBlank() || artist.artistImageLocked) continue
                if (existingPath.startsWith("http", ignoreCase = true)) continue
                if (isSavedPlaceholder(existingPath)) {
                    artistDao.updateArtistImageIfUnlocked(artist.id, null)
                    runCatching { File(existingPath).delete() }
                }
            }

            val candidates = artistDao.getAll().filter { artist ->
                !artist.artistImageLocked &&
                    !ArtistNames.isUnknown(artist.name) &&
                    (artist.artistImageUrl.isNullOrBlank() ||
                        (!artist.artistImageUrl.startsWith("http", ignoreCase = true) &&
                            !File(artist.artistImageUrl).exists()))
            }

            for ((index, artist) in candidates.withIndex()) {
                // Re-check lock state in case user edited the artist while we waited.
                val fresh = artistDao.getById(artist.id) ?: continue
                if (fresh.artistImageLocked) continue

                val localPath = fetchArtistImage(fresh.name)
                if (localPath != null) {
                    artistDao.updateArtistImageIfUnlocked(fresh.id, localPath)
                }

                if (index < candidates.lastIndex) {
                    delay(THROTTLE_MS)
                }
            }
        } finally {
            enrichMutex.unlock()
        }
    }

    /**
     * Explicitly re-fetches a portrait for [artistId] from Deezer and unlocks it
     * for future background refreshes if found. Returns the cached file path, or
     * null if no non-placeholder match was found (keeping any existing picture).
     */
    suspend fun refetchArtistImage(artistId: Long): String? = withContext(Dispatchers.IO) {
        val artist = artistDao.getById(artistId) ?: return@withContext null
        if (ArtistNames.isUnknown(artist.name)) return@withContext null

        val newPath = fetchArtistImage(artist.name) ?: return@withContext null
        val oldPath = artist.artistImageUrl
        artistDao.updateArtistImage(artistId, newPath, locked = false)
        deleteReplacedLocalImage(oldPath, newPath)
        newPath
    }

    /**
     * Copies a user-selected custom portrait into `<filesDir>/artist_images/`
     * and locks the artist so background refreshes will not overwrite it.
     */
    suspend fun saveCustomImage(artistId: Long, sourcePath: String): String? = withContext(Dispatchers.IO) {
        val artist = artistDao.getById(artistId) ?: return@withContext null
        val srcFile = File(sourcePath)
        if (!srcFile.exists() || !srcFile.isFile) return@withContext null

        val ext = srcFile.extension.lowercase().takeIf { it.isNotEmpty() } ?: "jpg"
        val safeName = sanitizeName(artist.name)
        val target = File(artistDir, "${safeName}_custom_${System.currentTimeMillis()}.$ext")
        return@withContext runCatching {
            srcFile.copyTo(target, overwrite = true)
            val oldPath = artist.artistImageUrl
            artistDao.updateArtistImage(artistId, target.absolutePath, locked = true)
            deleteReplacedLocalImage(oldPath, target.absolutePath)
            target.absolutePath
        }.getOrNull()
    }

    suspend fun fetchArtistImage(artistName: String): String? = withContext(Dispatchers.IO) {
        if (ArtistNames.isUnknown(artistName)) return@withContext null

        runCatching {
            val url = DEEZER_SEARCH_URL.toHttpUrl().newBuilder()
                .addQueryParameter("q", artistName)
                .addQueryParameter("limit", "10")
                .build()

            val client = okHttpClient.newBuilder()
                .callTimeout(10, TimeUnit.SECONDS)
                .build()
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string() ?: return@use null
                val root = json.parseToJsonElement(body).jsonObject
                val data = root["data"]?.jsonArray ?: return@use null

                val resultNames = data.map { element ->
                    element.jsonObject["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                }
                val matchIndex = bestMatch(artistName, resultNames) ?: return@use null
                val matchedObj = data[matchIndex].jsonObject
                val imageUrl = matchedObj["picture_xl"]?.jsonPrimitive?.contentOrNull
                    ?: matchedObj["picture_big"]?.jsonPrimitive?.contentOrNull
                    ?: matchedObj["picture_medium"]?.jsonPrimitive?.contentOrNull
                    ?: return@use null

                if (isPlaceholderUrl(imageUrl)) return@use null
                downloadAndCache(artistName, imageUrl)
            }
        }.onFailure { e ->
            Log.d(TAG, "Deezer artist lookup failed for '$artistName': ${e.message}")
        }.getOrNull()
    }

    private fun downloadAndCache(artistName: String, imageUrl: String): String? {
        val safeName = sanitizeName(artistName)
        val hash = sha1Short(imageUrl)
        val target = File(artistDir, "${safeName}_$hash.jpg")
        if (target.exists() && target.length() > 0L) {
            return if (target.length() in PLACEHOLDER_BYTE_SIZES) {
                runCatching { target.delete() }
                null
            } else {
                target.absolutePath
            }
        }

        return runCatching {
            val client = okHttpClient.newBuilder()
                .callTimeout(15, TimeUnit.SECONDS)
                .build()
            val req = Request.Builder().url(imageUrl).build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val bytes = resp.body?.bytes() ?: return@use null
                if (bytes.isEmpty() || bytes.size.toLong() in PLACEHOLDER_BYTE_SIZES) {
                    return@use null
                }
                target.writeBytes(bytes)
                target.absolutePath
            }
        }.onFailure { e ->
            Log.d(TAG, "Deezer image download failed for $imageUrl: ${e.message}")
        }.getOrNull()
    }

    private fun deleteReplacedLocalImage(oldPath: String?, newPath: String) {
        if (oldPath.isNullOrBlank() || oldPath == newPath) return
        if (oldPath.startsWith("http", ignoreCase = true)) return
        val marker = "${File.separator}artist_images${File.separator}"
        if (oldPath.contains(marker)) {
            runCatching { File(oldPath).delete() }
        }
    }

    private fun sanitizeName(name: String): String =
        name.replace(Regex("""[^\w\s]+"""), "")
            .trim()
            .replace(Regex("""\s+"""), "_")
            .take(40)
            .ifEmpty { "artist" }

    private fun sha1Short(input: String): String =
        MessageDigest.getInstance("SHA-1")
            .digest(input.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
            .take(12)

    companion object {
        private const val TAG = "ArtistImageService"
        private const val DEEZER_SEARCH_URL = "https://api.deezer.com/search/artist"
        private const val THROTTLE_MS = 2_000L

        /** Deezer grey silhouette JPEG byte sizes (xl / big / medium). */
        val PLACEHOLDER_BYTE_SIZES: Set<Long> = setOf(16802L, 5922L, 2603L)

        private val LETTER_OR_DIGIT = Regex("""[\p{L}\p{N}]""")

        private val ACCENTS = mapOf(
            'à' to 'a', 'á' to 'a', 'â' to 'a', 'ã' to 'a', 'ä' to 'a', 'å' to 'a',
            'ç' to 'c',
            'è' to 'e', 'é' to 'e', 'ê' to 'e', 'ë' to 'e',
            'ì' to 'i', 'í' to 'i', 'î' to 'i', 'ï' to 'i',
            'ñ' to 'n',
            'ò' to 'o', 'ó' to 'o', 'ô' to 'o', 'õ' to 'o', 'ö' to 'o', 'ø' to 'o',
            'ù' to 'u', 'ú' to 'u', 'û' to 'u', 'ü' to 'u',
            'ý' to 'y', 'ÿ' to 'y',
        )

        fun isPlaceholderUrl(url: String): Boolean = url.contains("/artist//")

        fun isSavedPlaceholder(path: String): Boolean = runCatching {
            val file = File(path)
            file.exists() && file.length() in PLACEHOLDER_BYTE_SIZES
        }.getOrDefault(false)

        fun bestMatch(artistName: String, resultNames: Iterable<String>): Int? {
            val wanted = normalizeName(artistName)
            if (wanted.isEmpty()) return null
            resultNames.forEachIndexed { index, candidate ->
                if (normalizeName(candidate) == wanted) return index
            }
            return null
        }

        fun normalizeName(name: String): String {
            val lower = name.lowercase().replace("&", "and")
            val sb = StringBuilder(lower.length)
            for (ch in lower) {
                val folded = ACCENTS[ch] ?: ch
                if (LETTER_OR_DIGIT.matches(folded.toString())) {
                    sb.append(folded)
                }
            }
            return sb.toString()
        }
    }
}
