package com.looper.music.features.sources

import com.looper.music.core.preferences.AppJsonStore
import com.looper.music.features.online.OnlineApi
import com.looper.music.features.online.StreamResolver
import com.looper.music.data.settings.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
private data class SourcesStorePayload(
    val items: List<SourceConfig> = emptyList(),
)

/**
 * Manages ordered [SourceConfig] entries in [AppJsonStore] (`sources`) with credentials
 * sealed via [SecretStore] (`src_<id>`).
 * Default priority order: `[Monochrome (off), JioSaavn (off), YouTube (on)]`.
 */
typealias SourceRegistryNotifier = SourceRegistry

@Singleton
class SourceRegistry @Inject constructor(
    private val jsonStore: AppJsonStore,
    private val secretStore: SecretStore,
    private val http: OkHttpClient,
    private val json: Json,
    private val onlineApi: OnlineApi,
    private val streamResolver: StreamResolver,
    private val settingsRepository: SettingsRepository,
) {
    private val mutex = Mutex()
    private val instances = ConcurrentHashMap<String, MusicSource>()
    private val sessionRejected = ConcurrentHashMap.newKeySet<String>()
    private val sessionDowngraded = ConcurrentHashMap.newKeySet<String>()

    private val _configs = MutableStateFlow(DEFAULTS)
    val configsFlow: StateFlow<List<SourceConfig>> = _configs.asStateFlow()
    val configs: List<SourceConfig> get() = _configs.value

    @Volatile
    private var loaded = false

    @Volatile
    var isLosslessOutputConnected: (() -> Boolean)? = null

    val hasBetterAboveYouTube: Boolean
        get() {
            val list = _configs.value
            val ytIndex = list.indexOfFirst { it.isYouTube }
            val limit = if (ytIndex == -1) list.size else ytIndex
            for (i in 0 until limit) {
                val c = list[i]
                if (c.enabled && canBeatYouTube(c.kind)) return true
            }
            return false
        }

    val activeConfigs: List<SourceConfig>
        get() {
            val normal = mutableListOf<SourceConfig>()
            val downgraded = mutableListOf<SourceConfig>()
            for (c in _configs.value) {
                if (!c.enabled) continue
                if (c.policy?.bitchordAuth == true) continue
                if (c.id in sessionRejected) continue
                if (c.policy?.checkValidLossless == true &&
                    isLosslessOutputConnected != null &&
                    !isLosslessOutputConnected!!.invoke()
                ) {
                    continue
                }
                if (c.id in sessionDowngraded) downgraded += c else normal += c
            }
            return normal + downgraded
        }

    suspend fun load(): List<SourceConfig> {
        if (loaded) return _configs.value
        return mutex.withLock {
            if (loaded) return@withLock _configs.value
            val saved = jsonStore.getJson<SourcesStorePayload>(STORE_KEY)?.items.orEmpty()
            val parsed = if (saved.isNotEmpty()) {
                val list = saved.filter { it.id.isNotEmpty() }.toMutableList()
                if (list.none { it.isYouTube }) {
                    list += SourceConfig.youtubeDefault
                }
                if (list.none { it.id == SourceConfig.JIOSAAVN_ID }) {
                    val ytIdx = list.indexOfFirst { it.isYouTube }.coerceAtLeast(0)
                    list.add(ytIdx, SourceConfig.jiosaavnDefault)
                }
                if (list.none { it.id == SourceConfig.MONOCHROME_ID }) {
                    val anchor = list.indexOfFirst {
                        it.id == SourceConfig.JIOSAAVN_ID || it.isYouTube
                    }.let { if (it == -1) list.size else it }
                    list.add(anchor, SourceConfig.monochromeDefault)
                }
                list
            } else {
                DEFAULTS
            }
            _configs.value = parsed
            loaded = true
            parsed
        }
    }

    private suspend fun saveLocked() {
        jsonStore.putJson(
            STORE_KEY,
            SourcesStorePayload(items = _configs.value.map { it.copy(secret = "") }),
        )
    }

    suspend fun add(config: SourceConfig, secret: String? = null) {
        load()
        mutex.withLock {
            var next = config
            val rawSecret = secret?.takeIf { it.isNotEmpty() } ?: config.secret.takeIf { it.isNotEmpty() }
            if (rawSecret != null) {
                val ref = config.secretRef ?: "src_${config.id}"
                secretStore.save(ref, rawSecret)
                next = config.copy(secretRef = ref, secret = "")
            }
            _configs.value = listOf(next) + _configs.value
            instances.remove(next.id)
            sessionRejected.remove(next.id)
            saveLocked()
        }
    }

    suspend fun update(config: SourceConfig, secret: String? = null) {
        load()
        mutex.withLock {
            var next = config
            val rawSecret = secret?.takeIf { it.isNotEmpty() } ?: config.secret.takeIf { it.isNotEmpty() }
            if (rawSecret != null) {
                val ref = config.secretRef ?: "src_${config.id}"
                secretStore.save(ref, rawSecret)
                next = config.copy(secretRef = ref, secret = "")
            }
            _configs.value = _configs.value.map { if (it.id == next.id) next else it }
            instances.remove(next.id)
            sessionRejected.remove(next.id)
            saveLocked()
        }
    }

    suspend fun remove(configId: String) {
        if (configId == SourceConfig.YOUTUBE_ID ||
            configId == SourceConfig.JIOSAAVN_ID ||
            configId == SourceConfig.MONOCHROME_ID
        ) {
            return
        }
        load()
        mutex.withLock {
            val target = _configs.value.firstOrNull { it.id == configId }
            target?.secretRef?.let { secretStore.delete(it) }
            _configs.value = _configs.value.filterNot { it.id == configId }
            instances.remove(configId)
            sessionRejected.remove(configId)
            sessionDowngraded.remove(configId)
            saveLocked()
        }
    }

    suspend fun reorder(oldIndex: Int, newIndex: Int) {
        load()
        mutex.withLock {
            val list = _configs.value.toMutableList()
            val targetIndex = if (oldIndex < newIndex) newIndex - 1 else newIndex
            if (oldIndex !in list.indices || targetIndex !in list.indices) return@withLock
            val item = list.removeAt(oldIndex)
            list.add(targetIndex, item)
            _configs.value = list
            saveLocked()
        }
    }

    fun markRejected(configId: String) {
        if (configId != SourceConfig.YOUTUBE_ID) sessionRejected += configId
    }

    fun markDowngraded(configId: String) {
        if (configId != SourceConfig.YOUTUBE_ID) sessionDowngraded += configId
    }

    fun configFor(configId: String): SourceConfig? =
        _configs.value.firstOrNull { it.id == configId }

    suspend fun sourceFor(configId: String): MusicSource? {
        instances[configId]?.let { return it }
        val cfg = configFor(configId) ?: return null
        val built = buildSource(cfg)
        instances[configId] = built
        return built
    }

    suspend fun buildSource(cfg: SourceConfig): MusicSource {
        if (cfg.isYouTube) {
            return YouTubeSource(
                config = cfg,
                onlineApi = onlineApi,
                streamResolver = streamResolver,
                settingsRepository = settingsRepository,
            )
        }
        val secret = cfg.secretRef?.let { secretStore.load(it) } ?: cfg.secret
        val hydrated = cfg.copy(secret = secret)
        return when (cfg.kind) {
            SourceKind.Youtube -> YouTubeSource(hydrated, onlineApi, streamResolver, settingsRepository)
            SourceKind.JioSaavn -> JioSaavnSource(hydrated, http, json)
            SourceKind.Monochrome -> MonochromeSource(hydrated, http, json)
            SourceKind.Subsonic -> SubsonicSource(hydrated, http, json)
            SourceKind.Jellyfin -> JellyfinSource(hydrated, http, json)
            SourceKind.Addon -> AddonSource(hydrated, http, json)
        }
    }

    suspend fun activeSources(): List<MusicSource> {
        load()
        return activeConfigs.mapNotNull { sourceFor(it.id) }
    }

    companion object {
        private const val STORE_KEY = "sources"
        private val DEFAULTS = listOf(
            SourceConfig.monochromeDefault,
            SourceConfig.jiosaavnDefault,
            SourceConfig.youtubeDefault,
        )

        fun canBeatYouTube(kind: SourceKind): Boolean =
            kind.canServeLossless || kind == SourceKind.JioSaavn

        fun generateId(): String {
            val chars = "abcdefghijklmnopqrstuvwxyz0123456789"
            val rng = SecureRandom()
            return buildString(8) {
                repeat(8) { append(chars[rng.nextInt(chars.length)]) }
            }
        }
    }
}
