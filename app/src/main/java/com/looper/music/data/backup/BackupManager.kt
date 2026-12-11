package com.looper.music.data.backup

import com.looper.music.core.preferences.AppJsonStore
import java.util.Base64
import com.looper.music.data.db.PlaylistDao
import com.looper.music.data.db.PlaylistEntity
import com.looper.music.data.db.SongDao
import com.looper.music.data.db.SongEntity
import com.looper.music.data.scanner.StorageAccess
import com.looper.music.data.settings.SettingsRepository
import com.looper.music.features.online.AuthSession
import com.looper.music.features.online.InnerTubeClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.security.SecureRandom
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class BackupFavorite(
    val path: String,
    val title: String,
    val artist: String? = null,
    val album: String? = null,
)

@Serializable
data class BackupPlaylist(
    val name: String,
    val songPaths: List<String>,
    val dateCreated: Long,
    val dateModified: Long,
    val lastPlayed: Long? = null,
    val coverPath: String? = null,
)

@Serializable
data class BackupPlayStat(
    val path: String,
    val title: String,
    val artist: String? = null,
    val album: String? = null,
    val playCount: Int = 0,
    val totalListenedMs: Long = 0L,
    val lastPlayed: Long? = null,
    val isFavorite: Boolean? = null,
    val lyricsOffsetMs: Int? = null,
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class LooperBackupPayload(
    @EncodeDefault(EncodeDefault.Mode.ALWAYS) val version: Int = 3,
    @EncodeDefault(EncodeDefault.Mode.ALWAYS) val favorites: List<BackupFavorite> = emptyList(),
    @EncodeDefault(EncodeDefault.Mode.ALWAYS) val playlists: List<BackupPlaylist> = emptyList(),
    @EncodeDefault(EncodeDefault.Mode.ALWAYS) val playStats: List<BackupPlayStat> = emptyList(),
    @EncodeDefault(EncodeDefault.Mode.ALWAYS) val customEqPresets: JsonArray = JsonArray(emptyList()),
    @EncodeDefault(EncodeDefault.Mode.ALWAYS) val excludedFolders: List<String> = emptyList(),
    val settings: JsonObject? = null,
    val account: AuthSession? = null,
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class EncryptedBackupEnvelope(
    @EncodeDefault(EncodeDefault.Mode.ALWAYS) val looperEncryptedBackup: Int = 1,
    @EncodeDefault(EncodeDefault.Mode.ALWAYS) val kdf: String = "pbkdf2-hmac-sha256",
    @EncodeDefault(EncodeDefault.Mode.ALWAYS) val iterations: Int = 310_000,
    @EncodeDefault(EncodeDefault.Mode.ALWAYS) val cipher: String = "aes-256-gcm",
    val salt: String,
    val nonce: String,
    val data: String,
    val mac: String,
)

data class BackupImportSummary(
    val favoritesRestored: Int = 0,
    val playlistsRestored: Int = 0,
    val playStatsRestored: Int = 0,
    val customEqPresetsRestored: Int = 0,
    val excludedFoldersRestored: Int = 0,
    val settingsRestored: Boolean = false,
    val accountRestored: Boolean? = null,
) {
    val totalRestoredCount: Int
        get() = favoritesRestored + playlistsRestored + playStatsRestored +
            customEqPresetsRestored + excludedFoldersRestored +
            (if (settingsRestored) 1 else 0) +
            (if (accountRestored == true) 1 else 0)
}

class BackupPasswordException : Exception("Invalid backup password or corrupted archive")

/**
 * Password lock for a backup that carries the signed-in account:
 * PBKDF2-HMAC-SHA256 (310,000 iterations) derives an AES-256-GCM key, so a
 * wrong password or a changed byte fails the GCM tag instead of yielding garbage.
 */
object BackupCrypto {
    const val MARKER = "looperEncryptedBackup"
    const val KDF_ITERATIONS = 310_000
    private const val MAX_ITERATIONS = 5_000_000
    private const val GCM_TAG_BITS = 128
    private const val GCM_TAG_BYTES = 16
    private const val SALT_BYTES = 16
    private const val NONCE_BYTES = 12

    fun isEncrypted(raw: String, json: Json): Boolean = runCatching {
        isEncrypted(json.parseToJsonElement(raw).jsonObject)
    }.getOrDefault(false)

    fun isEncrypted(envelope: JsonObject): Boolean =
        envelope[MARKER]?.jsonPrimitive?.intOrNull == 1

    fun encrypt(plaintext: String, password: String, json: Json): String =
        json.encodeToString(encryptToEnvelope(plaintext, password))

    fun encryptToEnvelope(plaintext: String, password: String): EncryptedBackupEnvelope {
        val rng = SecureRandom()
        val salt = ByteArray(SALT_BYTES).also { rng.nextBytes(it) }
        val nonce = ByteArray(NONCE_BYTES).also { rng.nextBytes(it) }
        val key = deriveKey(password, salt, KDF_ITERATIONS)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, nonce))
        val sealed = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val ciphertext = sealed.copyOfRange(0, sealed.size - GCM_TAG_BYTES)
        val mac = sealed.copyOfRange(sealed.size - GCM_TAG_BYTES, sealed.size)

        val encoder = Base64.getEncoder()
        return EncryptedBackupEnvelope(
            salt = encoder.encodeToString(salt),
            nonce = encoder.encodeToString(nonce),
            data = encoder.encodeToString(ciphertext),
            mac = encoder.encodeToString(mac),
        )
    }

    fun decrypt(raw: String, password: String, json: Json): String {
        val envelope = runCatching { json.parseToJsonElement(raw).jsonObject }
            .getOrElse { throw BackupPasswordException() }
        return decrypt(envelope, password)
    }

    fun decrypt(envelope: JsonObject, password: String): String {
        val iterations = envelope["iterations"]?.jsonPrimitive?.intOrNull
            ?.takeIf { it in 1..MAX_ITERATIONS } ?: throw BackupPasswordException()
        val decoder = Base64.getDecoder()
        fun decodeField(name: String): ByteArray = runCatching {
            val raw = envelope[name]?.jsonPrimitive?.contentOrNull ?: throw BackupPasswordException()
            decoder.decode(raw.replace(Regex("\\s+"), ""))
        }.getOrElse { throw BackupPasswordException() }

        val salt = decodeField("salt")
        val nonce = decodeField("nonce")
        val data = decodeField("data")
        val mac = decodeField("mac")
        if (salt.isEmpty() || nonce.isEmpty() || mac.size != GCM_TAG_BYTES) {
            throw BackupPasswordException()
        }

        val key = deriveKey(password, salt, iterations)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        return try {
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, nonce))
            String(cipher.doFinal(data + mac), Charsets.UTF_8)
        } catch (_: Exception) {
            throw BackupPasswordException()
        }
    }

    private fun deriveKey(password: String, salt: ByteArray, iterations: Int): SecretKeySpec {
        val spec = PBEKeySpec(password.toCharArray(), salt, iterations, 256)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return SecretKeySpec(factory.generateSecret(spec).encoded, "AES")
    }
}

/**
 * Full v3 JSON backup & restore compatible with Looper Music's PBKDF2-HMAC-SHA256
 * (310,000 iterations) + AES-256-GCM envelope.
 *
 * Exports and restores favorites, playlists (including `yt:`/`src:` paths and `coverPath`),
 * play stats (`playCount`, `totalListenedMs`, `lastPlayed`, `isFavorite`, `lyricsOffsetMs`),
 * `custom_eq_presets`, `excluded_folders`, full `AppSettingsState`, and optional
 * password-protected `AuthSession`.
 */
typealias ImportExportService = BackupManager

@Singleton
class BackupManager @Inject constructor(
    private val songDao: SongDao,
    private val playlistDao: PlaylistDao,
    private val settingsRepository: SettingsRepository,
    private val appJsonStore: AppJsonStore,
    private val innerTubeClient: InnerTubeClient,
    private val json: Json,
) {
    fun isEncrypted(raw: String): Boolean = BackupCrypto.isEncrypted(raw, json)

    suspend fun exportJson(password: String? = null): String = withContext(Dispatchers.IO) {
        val songs = songDao.observeAllSongs().first()
        val playlists = playlistDao.observeAll().first()
        val currentSettings = settingsRepository.settings.first()

        val eqPresets = (appJsonStore.getJsonElement(CUSTOM_EQ_PRESETS_KEY) as? JsonArray)
            ?: JsonArray(emptyList())
        val excluded = (StorageAccess.loadExcludedFolders(appJsonStore) + currentSettings.excludedFolders)
            .filter { it.isNotBlank() }
            .distinct()
        val settingsJsonObj = settingsMapToJsonObject(settingsRepository.exportSettingsMap())
        val account = if (!password.isNullOrEmpty()) innerTubeClient.authSession.value else null

        val payload = LooperBackupPayload(
            version = BACKUP_VERSION,
            favorites = songs.filter { it.isFavorite }.map {
                BackupFavorite(
                    path = it.path,
                    title = it.title,
                    artist = it.artist,
                    album = it.album,
                )
            },
            playlists = playlists.map {
                BackupPlaylist(
                    name = it.name,
                    songPaths = it.songPaths,
                    dateCreated = it.dateCreated,
                    dateModified = it.dateModified,
                    lastPlayed = it.lastPlayed,
                    coverPath = it.coverPath,
                )
            },
            playStats = songs.filter {
                it.playCount > 0 ||
                    it.totalListenedMs > 0L ||
                    it.lastPlayed != null ||
                    it.isFavorite ||
                    it.lyricsOffsetMs != null
            }.map {
                BackupPlayStat(
                    path = it.path,
                    title = it.title,
                    artist = it.artist,
                    album = it.album,
                    playCount = it.playCount,
                    totalListenedMs = it.totalListenedMs,
                    lastPlayed = it.lastPlayed,
                    isFavorite = it.isFavorite,
                    lyricsOffsetMs = it.lyricsOffsetMs,
                )
            },
            customEqPresets = eqPresets,
            excludedFolders = excluded,
            settings = settingsJsonObj,
            account = account,
        )

        val plain = json.encodeToString(payload)
        if (password.isNullOrEmpty()) plain else BackupCrypto.encrypt(plain, password, json)
    }

    suspend fun importJson(raw: String, password: String? = null): Int =
        importJsonDetailed(raw = raw, password = password, restoreSettings = true).totalRestoredCount

    suspend fun importJsonDetailed(
        raw: String,
        password: String? = null,
        restoreSettings: Boolean = true,
    ): BackupImportSummary = withContext(Dispatchers.IO) {
        val rootObj = json.parseToJsonElement(raw).jsonObject
        val plainText = if (BackupCrypto.isEncrypted(rootObj)) {
            if (password.isNullOrEmpty()) throw BackupPasswordException()
            BackupCrypto.decrypt(rootObj, password)
        } else {
            raw
        }

        val backupObj = json.parseToJsonElement(plainText).jsonObject
        val version = backupObj["version"]?.jsonPrimitive?.intOrNull
            ?: throw IllegalArgumentException("Missing backup version")
        if (version !in SUPPORTED_VERSIONS) {
            throw IllegalArgumentException("Unsupported backup version: $version")
        }

        val favoritesRestored = importFavorites(backupObj["favorites"] as? JsonArray)
        val playlistsRestored = importPlaylists(backupObj["playlists"] as? JsonArray)
        val playStatsRestored = importPlayStats(backupObj["playStats"] as? JsonArray)
        val customEqPresetsRestored = importCustomEqPresets(backupObj["customEqPresets"] as? JsonArray)
        val excludedFoldersRestored = importExcludedFolders(backupObj["excludedFolders"] as? JsonArray)

        var settingsRestored = false
        if (restoreSettings) {
            val settingsObj = backupObj["settings"] as? JsonObject
            if (settingsObj != null && settingsObj.isNotEmpty()) {
                settingsRepository.importSettingsMap(jsonObjectToSettingsMap(settingsObj))
                settingsRestored = true
            }
        }

        var accountRestored: Boolean? = null
        val accountEl = backupObj["account"]
        if (accountEl != null && accountEl !is JsonNull) {
            val session = runCatching { json.decodeFromJsonElement(AuthSession.serializer(), accountEl) }.getOrNull()
            if (session != null && session.cookie.isNotBlank()) {
                innerTubeClient.saveSession(session)
                accountRestored = innerTubeClient.authSession.value?.cookie == session.cookie
            } else {
                accountRestored = false
            }
        }

        BackupImportSummary(
            favoritesRestored = favoritesRestored,
            playlistsRestored = playlistsRestored,
            playStatsRestored = playStatsRestored,
            customEqPresetsRestored = customEqPresetsRestored,
            excludedFoldersRestored = excludedFoldersRestored,
            settingsRestored = settingsRestored,
            accountRestored = accountRestored,
        )
    }

    private suspend fun findSong(path: String?, title: String?, artist: String?): SongEntity? {
        if (!path.isNullOrBlank()) {
            songDao.getByPath(path)?.let { return it }
        }
        if (!title.isNullOrBlank()) {
            songDao.findByTitleAndArtist(title, artist)?.let { return it }
        }
        return null
    }

    private suspend fun importFavorites(array: JsonArray?): Int {
        if (array == null || array.isEmpty()) return 0
        val toUpdate = mutableListOf<SongEntity>()
        for (el in array) {
            val obj = el as? JsonObject ?: continue
            val path = obj["path"]?.jsonPrimitive?.contentOrNull
            val title = obj["title"]?.jsonPrimitive?.contentOrNull
            val artist = obj["artist"]?.jsonPrimitive?.contentOrNull
            val song = findSong(path, title, artist) ?: continue
            if (!song.isFavorite) {
                toUpdate += song.copy(isFavorite = true)
            }
        }
        if (toUpdate.isNotEmpty()) {
            songDao.updateAll(toUpdate)
        }
        return toUpdate.size
    }

    private suspend fun importPlaylists(array: JsonArray?): Int {
        if (array == null || array.isEmpty()) return 0
        var count = 0
        val now = System.currentTimeMillis()
        for (el in array) {
            val obj = el as? JsonObject ?: continue
            val name = obj["name"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() } ?: continue
            val songPaths = obj["songPaths"]?.jsonArray
                ?.mapNotNull { it.jsonPrimitive.contentOrNull }
                ?.distinct()
                ?: emptyList()
            val dateCreated = parseTimestampMs(obj["dateCreated"]) ?: now
            val dateModified = parseTimestampMs(obj["dateModified"]) ?: now
            val lastPlayed = parseTimestampMs(obj["lastPlayed"])
            val coverPath = obj["coverPath"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }

            val existing = playlistDao.getByName(name)
            if (existing == null) {
                playlistDao.upsert(
                    PlaylistEntity(
                        name = name,
                        songPaths = songPaths,
                        dateCreated = dateCreated,
                        dateModified = dateModified,
                        lastPlayed = lastPlayed,
                        coverPath = coverPath,
                    )
                )
            } else {
                val mergedPaths = (existing.songPaths + songPaths).distinct()
                val mergedLastPlayed = maxNullable(existing.lastPlayed, lastPlayed)
                playlistDao.update(
                    existing.copy(
                        songPaths = mergedPaths,
                        dateModified = now,
                        lastPlayed = mergedLastPlayed,
                        coverPath = existing.coverPath ?: coverPath,
                    )
                )
            }
            count++
        }
        return count
    }

    private suspend fun importPlayStats(array: JsonArray?): Int {
        if (array == null || array.isEmpty()) return 0
        val toUpdate = mutableListOf<SongEntity>()
        for (el in array) {
            val obj = el as? JsonObject ?: continue
            val path = obj["path"]?.jsonPrimitive?.contentOrNull
            val title = obj["title"]?.jsonPrimitive?.contentOrNull
            val artist = obj["artist"]?.jsonPrimitive?.contentOrNull
            val song = findSong(path, title, artist) ?: continue

            val importedPlayCount = obj["playCount"]?.jsonPrimitive?.intOrNull ?: 0
            val importedListenedMs = obj["totalListenedMs"]?.jsonPrimitive?.longOrNull ?: 0L
            val importedLastPlayed = parseTimestampMs(obj["lastPlayed"])
            val importedFavorite = obj["isFavorite"]?.jsonPrimitive?.booleanOrNull == true
            val importedLyricsOffsetMs = obj["lyricsOffsetMs"]?.jsonPrimitive?.intOrNull

            val nextPlayCount = maxOf(song.playCount, importedPlayCount)
            val nextListenedMs = maxOf(song.totalListenedMs, importedListenedMs)
            val nextLastPlayed = maxNullable(song.lastPlayed, importedLastPlayed)
            val nextFavorite = song.isFavorite || importedFavorite
            val nextOffset = song.lyricsOffsetMs ?: importedLyricsOffsetMs

            if (nextPlayCount != song.playCount ||
                nextListenedMs != song.totalListenedMs ||
                nextLastPlayed != song.lastPlayed ||
                nextFavorite != song.isFavorite ||
                nextOffset != song.lyricsOffsetMs
            ) {
                toUpdate += song.copy(
                    playCount = nextPlayCount,
                    totalListenedMs = nextListenedMs,
                    lastPlayed = nextLastPlayed,
                    isFavorite = nextFavorite,
                    lyricsOffsetMs = nextOffset,
                )
            }
        }
        if (toUpdate.isNotEmpty()) {
            songDao.updateAll(toUpdate)
        }
        return toUpdate.size
    }

    private suspend fun importCustomEqPresets(array: JsonArray?): Int {
        if (array == null || array.isEmpty()) return 0
        val existing = (appJsonStore.getJsonElement(CUSTOM_EQ_PRESETS_KEY) as? JsonArray)
            ?.toMutableList()
            ?: mutableListOf()
        val existingNames = existing.mapNotNull {
            (it as? JsonObject)?.get("name")?.jsonPrimitive?.contentOrNull
        }.toHashSet()

        var added = 0
        for (el in array) {
            val obj = el as? JsonObject ?: continue
            val name = obj["name"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() } ?: continue
            if (existingNames.add(name)) {
                existing += obj
                added++
            }
        }
        if (added > 0) {
            appJsonStore.putJsonElement(CUSTOM_EQ_PRESETS_KEY, JsonArray(existing))
        }
        return added
    }

    private suspend fun importExcludedFolders(array: JsonArray?): Int {
        if (array == null || array.isEmpty()) return 0
        val incoming = array.mapNotNull { it.jsonPrimitive.contentOrNull?.trim() }.filter { it.isNotEmpty() }
        if (incoming.isEmpty()) return 0

        val currentStore = StorageAccess.loadExcludedFolders(appJsonStore)
        val currentSettings = settingsRepository.settings.first().excludedFolders
        val merged = (currentStore + currentSettings + incoming).distinct()
        val addedCount = merged.size - (currentStore + currentSettings).distinct().size

        StorageAccess.saveExcludedFolders(appJsonStore, merged)
        settingsRepository.updateExcludedFolders(merged)
        return maxOf(addedCount, incoming.size)
    }

    private fun settingsMapToJsonObject(map: Map<String, Any?>): JsonObject =
        JsonObject(
            map.mapNotNull { (k, v) ->
                val el = when (v) {
                    null -> JsonNull
                    is Boolean -> JsonPrimitive(v)
                    is Float -> if (v.isFinite()) JsonPrimitive(v) else return@mapNotNull null
                    is Double -> if (v.isFinite()) JsonPrimitive(v) else return@mapNotNull null
                    is Number -> JsonPrimitive(v)
                    is String -> JsonPrimitive(v)
                    is Iterable<*> -> JsonArray(v.map { item -> JsonPrimitive(item?.toString().orEmpty()) })
                    else -> JsonPrimitive(v.toString())
                }
                k to el
            }.toMap()
        )

    private fun jsonObjectToSettingsMap(obj: JsonObject): Map<String, Any?> {
        val out = linkedMapOf<String, Any?>()
        for ((k, v) in obj) {
            out[k] = when (v) {
                is JsonNull -> null
                is JsonPrimitive -> when {
                    v.isString -> v.content
                    v.booleanOrNull != null -> v.booleanOrNull
                    v.intOrNull != null -> v.intOrNull
                    v.longOrNull != null -> v.longOrNull
                    v.doubleOrNull != null -> v.doubleOrNull
                    else -> v.content
                }
                else -> v.toString()
            }
        }
        return out
    }

    private fun parseTimestampMs(el: JsonElement?): Long? {
        if (el == null || el is JsonNull) return null
        val prim = el as? JsonPrimitive ?: return null
        prim.longOrNull?.let { return it }
        val text = prim.contentOrNull?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        text.toLongOrNull()?.let { return it }
        return runCatching { Instant.parse(text).toEpochMilli() }.getOrNull()
            ?: runCatching { LocalDateTime.parse(text).toInstant(ZoneOffset.UTC).toEpochMilli() }.getOrNull()
    }

    private fun maxNullable(a: Long?, b: Long?): Long? = when {
        a == null -> b
        b == null -> a
        else -> maxOf(a, b)
    }

    companion object {
        private const val BACKUP_VERSION = 3
        private const val CUSTOM_EQ_PRESETS_KEY = AppJsonStore.Keys.CUSTOM_EQ_PRESETS
        private val SUPPORTED_VERSIONS = setOf(1, 2, 3)
    }
}
