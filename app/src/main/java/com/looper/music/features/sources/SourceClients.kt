package com.looper.music.features.sources

import com.looper.music.core.defaults.SourceQuality
import com.looper.music.data.settings.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 1:1 port of Addon exceptions (`lib/features/sources/data/addon/addon_client.dart`).
 */
open class AddonException(override val message: String) : Exception(message)
class BitChordOnlyException(message: String = "BitChord only") : AddonException(message)
class AddonRejectedException(message: String = "Addon rejected") : AddonException(message)
class AddonUnreachableException(message: String = "Addon unreachable") : AddonException(message)

/**
 * 1:1 port of `AddonTrack`, `AddonStreamAnswer`, `AddonClient` (`addon_models.dart`, `addon_client.dart`).
 */
data class AddonTrack(
    val id: String,
    val title: String,
    val artist: String = "",
    val album: String? = null,
    val durationMs: Long? = null,
    val artworkUrl: String? = null,
)

data class AddonStreamAnswer(
    val url: String,
    val mimeType: String? = null,
    val bitrateKbps: Int? = null,
)

class AddonClient(private val delegate: AddonSource) {
    suspend fun health(): SourceHealth = delegate.health()
    suspend fun search(query: String, limit: Int = 20): List<SourceTrack> = delegate.search(query, limit)
    suspend fun stream(trackId: String, request: StreamRequest = StreamRequest.Best): SourceStream? =
        delegate.stream(trackId, request)
}

/**
 * 1:1 port of `JellyfinTrack` & `JellyfinApi` (`lib/features/sources/data/jellyfin/jellyfin_api.dart`).
 */
data class JellyfinTrack(
    val id: String,
    val title: String,
    val artist: String = "",
    val album: String? = null,
    val durationMs: Long? = null,
)

class JellyfinApi(private val delegate: JellyfinSource) {
    suspend fun health(): SourceHealth = delegate.health()
    suspend fun search(query: String, limit: Int = 20): List<SourceTrack> = delegate.search(query, limit)
    suspend fun stream(trackId: String, request: StreamRequest = StreamRequest.Best): SourceStream? =
        delegate.stream(trackId, request)
}

/**
 * 1:1 port of `JioSaavnTrack`, `JioSaavnApi`, `JioSaavnCrypto` (`jiosaavn_api.dart`, `jiosaavn_crypto.dart`).
 */
data class JioSaavnTrack(
    val id: String,
    val title: String,
    val artist: String = "",
    val album: String? = null,
    val durationMs: Long? = null,
    val encryptedMediaUrl: String? = null,
)

class JioSaavnApi(private val delegate: JioSaavnSource) {
    suspend fun health(): SourceHealth = delegate.health()
    suspend fun search(query: String, limit: Int = 20): List<SourceTrack> = delegate.search(query, limit)
    suspend fun stream(trackId: String, request: StreamRequest = StreamRequest.Best): SourceStream? =
        delegate.stream(trackId, request)
}

object JioSaavnCrypto {
    fun md5Hex(input: String): String {
        val bytes = MessageDigest.getInstance("MD5").digest(input.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }
}

/**
 * 1:1 port of `SubsonicSong`, `SubsonicApi`, `SubsonicAuthException`, `SubsonicHttpException` (`subsonic_api.dart`).
 */
data class SubsonicSong(
    val id: String,
    val title: String,
    val artist: String = "",
    val album: String? = null,
    val durationSec: Int? = null,
)

class SubsonicAuthException(override val message: String = "Subsonic authentication failed") : Exception(message)
class SubsonicHttpException(val statusCode: Int, override val message: String) : Exception(message)

class SubsonicApi(private val delegate: SubsonicSource) {
    suspend fun health(): SourceHealth = delegate.health()
    suspend fun search(query: String, limit: Int = 20): List<SourceTrack> = delegate.search(query, limit)
    suspend fun stream(trackId: String, request: StreamRequest = StreamRequest.Best): SourceStream? =
        delegate.stream(trackId, request)
}

/**
 * 1:1 port of `SourceIsrcCache` (`lib/features/sources/data/source_isrc_cache.dart`).
 */
@Singleton
class SourceIsrcCache @Inject constructor() {
    private val map = LinkedHashMap<String, String>(128, 0.75f, true)

    @Synchronized
    fun get(key: String): String? = map[key]

    @Synchronized
    fun put(key: String, isrc: String) {
        if (map.size >= 256) {
            val oldest = map.keys.firstOrNull()
            if (oldest != null) map.remove(oldest)
        }
        map[key] = isrc
    }
}

/**
 * 1:1 port of `SourceSettings` & `SourceSettingsNotifier` (`lib/features/sources/presentation/sources_providers.dart`).
 */
data class SourceSettings(
    val quality: SourceQuality = SourceQuality.Lossless,
    val preferredSourceId: String? = null,
)

@Singleton
class SourceSettingsNotifier @Inject constructor(
    private val settingsRepository: SettingsRepository,
) {
    val state: Flow<SourceSettings> = settingsRepository.settings.map { s ->
        SourceSettings(quality = s.sourceDownloadQuality)
    }

    suspend fun setQuality(quality: SourceQuality) {
        settingsRepository.updateSourceDownloadQuality(quality)
    }
}
