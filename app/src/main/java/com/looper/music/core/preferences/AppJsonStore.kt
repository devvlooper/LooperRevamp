package com.looper.music.core.preferences

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Per-key JSON file store under `filesDir/local_prefs/<key>.json` with an in-memory
 * [ConcurrentHashMap] cache and atomic [Dispatchers.IO] writes (temp file + rename).
 *
 * Replicates `LocalJsonStore` from Flutter for non-Room preferences & caches such as
 * `excluded_folders`, `custom_eq_presets`, `sources`, `saf_persisted_tree_uris`, etc.
 */
typealias LocalJsonStore = AppJsonStore

@Singleton
class AppJsonStore @Inject constructor(
    @ApplicationContext private val context: Context,
    @PublishedApi internal val json: Json,
) {
    private val cache = ConcurrentHashMap<String, String>()
    private val keyMutexes = ConcurrentHashMap<String, Mutex>()

    private val prefsDir: File by lazy {
        File(context.filesDir, DIR_NAME).apply { mkdirs() }
    }

    private fun mutexFor(key: String): Mutex =
        keyMutexes.computeIfAbsent(key) { Mutex() }

    private fun safeFileName(key: String): String =
        key.replace(Regex("[^a-zA-Z0-9._-]"), "_")

    private fun fileFor(key: String): File =
        File(prefsDir, "${safeFileName(key)}.json")

    /**
     * Preloads the given [preloadKeys] into the in-memory cache.
     */
    suspend fun init(preloadKeys: List<String> = DEFAULT_PRELOAD_KEYS) = withContext(Dispatchers.IO) {
        for (key in preloadKeys) {
            val file = fileFor(key)
            if (file.exists() && file.canRead()) {
                runCatching { file.readText(Charsets.UTF_8) }
                    .getOrNull()
                    ?.let { cache[key] = it }
            }
        }
    }

    /**
     * Synchronous read from the in-memory cache (returns null if not yet loaded).
     */
    fun getStringSync(key: String): String? = cache[key]

    /**
     * Reads the raw JSON string stored under [key], checking memory cache first.
     */
    suspend fun getString(key: String): String? {
        cache[key]?.let { return it }
        return withContext(Dispatchers.IO) {
            mutexFor(key).withLock {
                cache[key]?.let { return@withContext it }
                val file = fileFor(key)
                if (!file.exists() || !file.canRead()) return@withContext null
                runCatching { file.readText(Charsets.UTF_8) }
                    .getOrNull()
                    ?.also { cache[key] = it }
            }
        }
    }

    /**
     * Writes a raw JSON [value] under [key] atomically (temp file + rename).
     */
    suspend fun putString(key: String, value: String) {
        cache[key] = value
        withContext(Dispatchers.IO) {
            mutexFor(key).withLock {
                runCatching {
                    val target = fileFor(key)
                    target.parentFile?.mkdirs()
                    val tmp = File(prefsDir, "${safeFileName(key)}.json.tmp")
                    tmp.writeText(value, Charsets.UTF_8)
                    if (!tmp.renameTo(target)) {
                        target.writeText(value, Charsets.UTF_8)
                        tmp.delete()
                    }
                }
            }
        }
    }

    /**
     * Reads and parses a [JsonElement] stored under [key].
     */
    suspend fun getJsonElement(key: String): JsonElement? {
        val raw = getString(key) ?: return null
        return runCatching { json.parseToJsonElement(raw) }.getOrNull()
    }

    /**
     * Encodes and writes a [JsonElement] under [key].
     */
    suspend fun putJsonElement(key: String, value: JsonElement) {
        putString(key, json.encodeToString(JsonElement.serializer(), value))
    }

    /**
     * Synchronous typed decode from the in-memory cache.
     */
    inline fun <reified T> getJsonSync(key: String): T? {
        val raw = getStringSync(key) ?: return null
        return runCatching { json.decodeFromString<T>(raw) }.getOrNull()
    }

    /**
     * Reads and decodes a typed JSON value stored under [key].
     */
    suspend inline fun <reified T> getJson(key: String): T? {
        val raw = getString(key) ?: return null
        return runCatching { json.decodeFromString<T>(raw) }.getOrNull()
    }

    /**
     * Encodes and atomically writes [value] under [key].
     */
    suspend inline fun <reified T> putJson(key: String, value: T) {
        val encoded = json.encodeToString(value)
        putString(key, encoded)
    }

    /**
     * Removes [key] from memory cache and disk.
     */
    suspend fun remove(key: String) {
        cache.remove(key)
        withContext(Dispatchers.IO) {
            mutexFor(key).withLock {
                runCatching {
                    val file = fileFor(key)
                    if (file.exists()) file.delete()
                    val tmp = File(prefsDir, "${safeFileName(key)}.json.tmp")
                    if (tmp.exists()) tmp.delete()
                }
            }
        }
    }

    /**
     * Clears all stored keys in memory and on disk.
     */
    suspend fun clear() {
        cache.clear()
        withContext(Dispatchers.IO) {
            runCatching {
                prefsDir.listFiles()?.forEach { it.delete() }
            }
        }
    }

    /**
     * Lists all keys currently persisted on disk.
     */
    suspend fun keys(): Set<String> = withContext(Dispatchers.IO) {
        val diskKeys = prefsDir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".json") }
            ?.map { it.name.removeSuffix(".json") }
            ?.toSet()
            ?: emptySet()
        diskKeys + cache.keys
    }

    companion object {
        private const val DIR_NAME = "local_prefs"

        val DEFAULT_PRELOAD_KEYS = listOf(
            Keys.EXCLUDED_FOLDERS,
            Keys.CUSTOM_EQ_PRESETS,
            Keys.SAF_PERSISTED_TREE_URIS,
            Keys.ONLINE_HOME_CACHE,
            Keys.ONLINE_HOME_LOADED_AT,
            Keys.ONLINE_HOME_FEED,
            Keys.ONLINE_ARTISTS_FOR_YOU,
        )
    }

    object Keys {
        const val EXCLUDED_FOLDERS = "excluded_folders"
        const val RECENT_SEARCHES = "recent_searches"
        const val QUALITY_REPORTS = "quality_reports"
        const val SOURCES = "sources"
        const val ONLINE_VISITOR = "online_visitor"
        const val YTM_SYNC_QUEUE = "ytm_sync_queue_v1"
        const val TASTE_PROFILE = "taste_profile_v2"
        const val ONLINE_TASTE = "online_taste"
        const val NOT_INTERESTED = "not_interested"
        const val REC_SEARCH_CACHE = "rec_search_cache_v1"
        const val GUEST_RESOLVER_CACHE = "guest_resolver_cache_v2"
        const val ONLINE_ACCOUNT_PREFIX = "online_account_"
        const val ONLINE_DOWNLOAD_DIRS = "online_download_dirs"
        const val ANIMATED_ARTWORK_INDEX = "animated_artwork_index_v2"
        const val YT_VIDEO_COUNTERPART = "yt_video_counterpart_v1"
        const val CROSSMIX_SETTINGS = "crossmix_settings_v1"
        const val CROSSMIX_ANALYSIS_PREFIX = "crossmix_analysis_v2_"
        const val AUDIO_LAB_SETTINGS = "audio_lab_settings_v1"
        const val CUSTOM_EQ_PRESETS = "custom_eq_presets"
        const val AUTOEQ_PREFIX = "autoeq_"
        const val BITPERFECT_BLOCKERS_BACKUP = "bitperfect_blockers_backup_v1"
        const val SUPPORT_SHEET = "support_sheet"
        const val REMOTE_MESSAGES = "remote_messages_v1"
        const val UPDATE_NOTIFIED_VERSION = "update_notified_version"
        const val SAF_PERSISTED_TREE_URIS = "saf_persisted_tree_uris"
        const val ONLINE_HOME_CACHE = "online_home_cache"
        const val ONLINE_HOME_LOADED_AT = "online_home_loaded_at"
        const val ONLINE_HOME_FEED = "online_home_feed_v1"
        const val ONLINE_ARTISTS_FOR_YOU = "online_artists_for_you_v1"

        fun onlineAccountKey(suffix: String): String = "${ONLINE_ACCOUNT_PREFIX}${suffix}_v1"
        fun crossmixAnalysisKey(id: String): String = "${CROSSMIX_ANALYSIS_PREFIX}$id"
        fun autoEqKey(id: String): String = "${AUTOEQ_PREFIX}$id"
    }
}
