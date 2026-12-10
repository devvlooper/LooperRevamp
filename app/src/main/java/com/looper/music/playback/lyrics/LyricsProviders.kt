package com.looper.music.playback.lyrics

import android.util.Base64
import com.looper.music.data.db.SongDao
import com.looper.music.data.db.SongEntity
import com.looper.music.data.settings.AppSettingsState
import com.looper.music.data.settings.SettingsRepository
import com.looper.music.features.artwork.AppleWebToken
import com.looper.music.features.online.InnerTubeClient
import com.looper.music.features.online.InnerTubeClients
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import java.io.File
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs
import kotlin.random.Random

data class LyricsProviderMeta(
    val id: String,
    val displayName: String,
    val bestLevel: Int, // 1=plain, 2=line, 3=word, 4=syllable
    val plainOnly: Boolean = false,
)

data class LyricsFetchResult(
    val lrc: String?,
    val providerId: String,
    val level: Int,
    val failed: Boolean = false,
    val rateLimited: Boolean = false,
)

object LyricsLevel {
    const val NONE = 0
    const val PLAIN = 1
    const val LINE = 2
    const val WORD = 3
    const val SYLLABLE = 4

    private val lineTimeTag = Regex("""\[\d{1,3}:\d{2}(?:[:.]\d{2,3})?]""")
    private val enhancedWordTag = Regex("""<\d{1,3}:\d{2}""")
    private val leadingTimeTags = Regex("""^(?:\[\d{1,3}:\d{2}(?:[:.]\d{2,3})?])+""")
    private val timingLine = Regex("""^\[w:([0-9,;]*)]$""")
    private val bgLine = Regex("""^\[bg:(.*)]$""")

    fun of(raw: String?): Int {
        if (raw.isNullOrBlank() || raw.startsWith("[source:not_found]", ignoreCase = true)) return NONE
        if (!lineTimeTag.containsMatchIn(raw)) return PLAIN
        val hasW = raw.contains("\n[w:") || raw.startsWith("[w:") || enhancedWordTag.containsMatchIn(raw)
        if (!hasW) return LINE
        return if (hasLetterTiming(raw)) SYLLABLE else WORD
    }

    private fun hasLetterTiming(lrc: String): Boolean {
        var text = ""
        for (rawLine in lrc.lineSequence()) {
            val line = rawLine.trim()
            val timing = timingLine.matchEntire(line)
            if (timing == null) {
                val bg = bgLine.matchEntire(line)
                text = bg?.groupValues?.get(1)?.trim()
                    ?: line.replaceFirst(leadingTimeTags, "").trim()
                continue
            }
            var cursor = 0
            for (entry in timing.groupValues[1].split(';')) {
                val fields = entry.split(',')
                val len = if (fields.size == 3) fields[2].toIntOrNull() else null
                if (len == null || len <= 0) break
                cursor += len
                if (cursor >= text.length) break
                if (cursor > 0 && !text[cursor - 1].isWhitespace() && !text[cursor].isWhitespace()) {
                    return true
                }
            }
        }
        return false
    }
}

object LyricsProviderRegistry {
    val all: List<LyricsProviderMeta> = LyricsProviderInfo.all.map { info ->
        LyricsProviderMeta(
            id = info.id,
            displayName = info.label,
            bestLevel = info.bestLevel,
            plainOnly = info.plainOnly,
        )
    }

    fun byId(id: String): LyricsProviderMeta? = all.firstOrNull { it.id.equals(id, ignoreCase = true) }

    fun resolveOrder(stored: List<String>, legacyPrimary: String? = null): List<String> =
        LyricsProviderInfo.order(stored, legacyPrimary)
}

@Singleton
class LyricsFetcher @Inject constructor(
    private val http: OkHttpClient,
    private val json: Json,
    private val cache: LyricsCache,
    private val innerTube: InnerTubeClient,
    private val settingsRepository: SettingsRepository,
    private val musicBrainzIsrc: MusicBrainzIsrc,
    private val appleWebToken: AppleWebToken,
    private val songDao: SongDao,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _backgroundUpgrades = MutableSharedFlow<Pair<String, LyricsFetchResult>>(extraBufferCapacity = 8)
    val backgroundUpgrades: SharedFlow<Pair<String, LyricsFetchResult>> = _backgroundUpgrades.asSharedFlow()

    private val looperHeaders = mapOf(
        "User-Agent" to "LooperPlayer (https://github.com/devvlooper/LooperMusic)",
        "Accept" to "application/json, application/ttml+xml, */*",
    )
    private val browserHeaders = mapOf(
        "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/127.0.0.0 Safari/537.36",
        "Accept" to "application/json, text/plain, */*",
    )
    private val firefoxHeaders = mapOf(
        "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:109.0) Gecko/20100101 Firefox/115.0",
        "Accept" to "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
        "Accept-Language" to "en-US,en;q=0.5",
    )

    private val mxmMutex = Mutex()
    private var lastMxmCallMs = 0L
    @Volatile private var mxmToken: String? = null
    @Volatile private var mxmPausedUntilMs = 0L

    private val cooldownUntil = ConcurrentHashMap<String, Long>()
    private val consecutiveFailures = ConcurrentHashMap<String, Int>()
    private val upgradingJobs = ConcurrentHashMap<String, Deferred<LyricsFetchResult?>>()
    private val inFlightFetches = ConcurrentHashMap<String, Deferred<LyricsFetchResult?>>()

    suspend fun fetchForSong(
        song: SongEntity,
        includeInstrumental: Boolean = false,
    ): LyricsFetchResult? = fetchLyrics(
        title = song.title,
        artist = song.artist,
        album = song.album,
        durationSeconds = ((song.durationMs ?: 0L) / 1000L).toInt(),
        videoId = song.videoId,
        filePath = song.path,
        includeInstrumental = includeInstrumental,
    )

    suspend fun fetchLyrics(
        title: String,
        artist: String?,
        album: String?,
        durationSeconds: Int,
        videoId: String? = null,
        providerOrder: List<String>? = null,
        disabledProviders: Set<String>? = null,
        filePath: String? = null,
        isrc: String? = null,
        includeInstrumental: Boolean = false,
    ): LyricsFetchResult? = withContext(Dispatchers.IO) {
        val songKey = cache.keyFor(artist, title)
        inFlightFetches[songKey]?.let { existing ->
            return@withContext existing.await()
        }

        val deferred = async {
            performFetchLyrics(
                title = title,
                artist = artist,
                album = album,
                durationSeconds = durationSeconds,
                videoId = videoId,
                providerOrder = providerOrder,
                disabledProviders = disabledProviders,
                filePath = filePath,
                isrc = isrc,
                includeInstrumental = includeInstrumental,
            )
        }
        inFlightFetches[songKey] = deferred
        try {
            deferred.await()
        } finally {
            inFlightFetches.remove(songKey, deferred)
        }
    }

    private suspend fun performFetchLyrics(
        title: String,
        artist: String?,
        album: String?,
        durationSeconds: Int,
        videoId: String?,
        providerOrder: List<String>?,
        disabledProviders: Set<String>?,
        filePath: String?,
        isrc: String?,
        includeInstrumental: Boolean,
    ): LyricsFetchResult? {
        val settings = settingsRepository.settings.first()
        val resolvedPath = filePath ?: songDao.findByTitleAndArtist(title, artist)?.path

        // 1. Active cache check
        val cached = cache.getActive(artist, title)
        if (!cached.isNullOrBlank() && !cached.startsWith(NOT_FOUND_TAG, ignoreCase = true)) {
            val cachedLevel = LyricsLevel.of(cached)
            val sourceId = extractSourceTag(cached) ?: "cache"
            if (canUpgrade(cached, cachedLevel) && settings.enableInternet) {
                launchSilentUpgrade(
                    title = title,
                    artist = artist,
                    album = album,
                    durationSeconds = durationSeconds,
                    videoId = videoId,
                    currentLrc = cached,
                    currentLevel = cachedLevel,
                    filePath = resolvedPath,
                    isrc = isrc,
                    settings = settings,
                )
            }
            return LyricsFetchResult(lrc = cached, providerId = sourceId, level = cachedLevel)
        }

        // 2. Local embedded (Id3SyltReader -> FieldKey.LYRICS) & sidecar (.lrc / .txt)
        val localResult = readLocalWithTagInfo(resolvedPath)
        if (localResult.lrc != null) {
            val level = LyricsLevel.of(localResult.lrc)
            val src = extractSourceTag(localResult.lrc) ?: "local"
            cache.putActive(artist, title, localResult.lrc)
            if (canUpgrade(localResult.lrc, level) && settings.enableInternet) {
                launchSilentUpgrade(
                    title = title,
                    artist = artist,
                    album = album,
                    durationSeconds = durationSeconds,
                    videoId = videoId,
                    currentLrc = localResult.lrc,
                    currentLevel = level,
                    filePath = resolvedPath,
                    isrc = isrc ?: localResult.embeddedIsrc,
                    settings = settings,
                )
            }
            return LyricsFetchResult(lrc = localResult.lrc, providerId = src, level = level)
        }

        // 3. Skip automatic online lookup for instrumentals unless explicitly requested
        if (!includeInstrumental && isInstrumentalTitle(title)) {
            return null
        }

        // 4. Online chain (respecting enableInternet, autoLyricsFallback, lyricsProviderOrder, lyricsProvidersOff)
        val effectiveChain = resolveEffectiveChain(settings, providerOrder, disabledProviders)
        val networkAllowed = settings.enableInternet
        val resolvedIsrc = isrc ?: localResult.embeddedIsrc

        val (best, allKnown) = raceProviderChain(
            chain = effectiveChain,
            title = title,
            artist = artist,
            album = album,
            durationSeconds = durationSeconds,
            videoId = videoId,
            isrc = resolvedIsrc,
            networkAllowed = networkAllowed,
        )

        if (best != null && best.lrc != null) {
            val tagged = tagWithSource(best.lrc, best.providerId)
            cache.putActive(artist, title, tagged)
            val finalResult = best.copy(lrc = tagged)
            if (canUpgrade(tagged, finalResult.level) && networkAllowed) {
                launchSilentUpgrade(
                    title = title,
                    artist = artist,
                    album = album,
                    durationSeconds = durationSeconds,
                    videoId = videoId,
                    currentLrc = tagged,
                    currentLevel = finalResult.level,
                    filePath = resolvedPath,
                    isrc = resolvedIsrc,
                    settings = settings,
                )
            }
            return finalResult
        }

        if (allKnown && networkAllowed && cached == null) {
            cache.putActive(artist, title, NOT_FOUND_TAG)
        }
        return null
    }

    private fun resolveEffectiveChain(
        settings: AppSettingsState,
        orderOverride: List<String>?,
        disabledOverride: Set<String>?,
    ): List<String> {
        val ordered = LyricsProviderRegistry.resolveOrder(
            stored = orderOverride ?: settings.lyricsProviderOrder,
            legacyPrimary = settings.lyricsProvider,
        )
        val disabled = (disabledOverride ?: settings.lyricsProvidersOff.toSet())
            .map { it.uppercase() }
            .toSet()
        val enabled = ordered.filter { it.uppercase() !in disabled }
        return if (settings.autoLyricsFallback) enabled else enabled.take(1)
    }

    private suspend fun raceProviderChain(
        chain: List<String>,
        title: String,
        artist: String?,
        album: String?,
        durationSeconds: Int,
        videoId: String?,
        isrc: String?,
        networkAllowed: Boolean,
        minLevelExclusive: Int = 0,
    ): Pair<LyricsFetchResult?, Boolean> {
        if (chain.isEmpty()) return null to true

        val candidates = mutableListOf<Pair<Int, LyricsFetchResult>>()
        var allKnown = true
        val waves = chain.chunked(WAVE_SIZE)

        for (waveIndex in waves.indices) {
            val wave = waves[waveIndex]
            val waveResults = coroutineScope {
                wave.mapIndexed { offset, providerId ->
                    val chainIdx = waveIndex * WAVE_SIZE + offset
                    async {
                        val meta = LyricsProviderRegistry.byId(providerId)
                        if (meta != null && meta.bestLevel <= minLevelExclusive) {
                            chainIdx to LyricsFetchResult(null, providerId, 0)
                        } else {
                            val res = withTimeoutOrNull(WAVE_TIMEOUT_MS) {
                                fetchFromProvider(
                                    providerId = providerId,
                                    title = title,
                                    artist = artist,
                                    album = album,
                                    durationSeconds = durationSeconds,
                                    videoId = videoId,
                                    isrc = isrc,
                                    networkAllowed = networkAllowed,
                                )
                            } ?: LyricsFetchResult(null, providerId, 0, failed = true)
                            chainIdx to res
                        }
                    }
                }.awaitAll()
            }

            for ((idx, res) in waveResults) {
                if (res.failed || res.rateLimited) allKnown = false
                if (!res.lrc.isNullOrBlank() && res.level > minLevelExclusive) {
                    candidates += idx to res
                }
            }

            if (candidates.isNotEmpty()) {
                val highestLevel = candidates.maxOf { it.second.level }
                if (highestLevel >= LyricsLevel.WORD || waveIndex == waves.lastIndex) {
                    break
                }
                // Brief grace check on the next wave for word-synced providers when we only have line/plain
                val nextWave = waves[waveIndex + 1]
                val hasWordCapableNext = nextWave.any {
                    (LyricsProviderRegistry.byId(it)?.bestLevel ?: 0) >= LyricsLevel.WORD
                }
                if (!hasWordCapableNext) break

                val graceMs = if (highestLevel >= LyricsLevel.WORD) GRACE_WORD_MS else GRACE_DEFAULT_MS
                val graceResults = withTimeoutOrNull(graceMs) {
                    coroutineScope {
                        nextWave.mapIndexed { offset, providerId ->
                            val chainIdx = (waveIndex + 1) * WAVE_SIZE + offset
                            async {
                                val res = fetchFromProvider(
                                    providerId = providerId,
                                    title = title,
                                    artist = artist,
                                    album = album,
                                    durationSeconds = durationSeconds,
                                    videoId = videoId,
                                    isrc = isrc,
                                    networkAllowed = networkAllowed,
                                )
                                chainIdx to res
                            }
                        }.awaitAll()
                    }
                }.orEmpty()
                for ((idx, res) in graceResults) {
                    if (!res.lrc.isNullOrBlank() && res.level > minLevelExclusive) {
                        candidates += idx to res
                    }
                }
                break
            }
        }

        if (candidates.isEmpty()) return null to allKnown

        val best = candidates.sortedWith(
            compareByDescending<Pair<Int, LyricsFetchResult>> { it.second.level }
                .thenBy { it.first }
        ).first().second
        return best to true
    }

    fun canUpgrade(lrc: String?, level: Int = LyricsLevel.of(lrc)): Boolean {
        if (lrc.isNullOrBlank()) return false
        if (cache.isProtected(lrc)) return false
        return level in LyricsLevel.PLAIN..LyricsLevel.LINE
    }

    /**
     * "Find word-synced lyrics" in the lyrics menu: the best word-timed
     * lyrics the switched-on services have.
     */
    suspend fun findWordSynced(song: SongEntity): LyricsFetchResult? =
        findAbove(song, LyricsLevel.LINE)

    /**
     * "Find synced lyrics" in the lyrics menu: asks the switched-on services
     * for synced lyrics (line or better).
     */
    suspend fun findSynced(song: SongEntity): LyricsFetchResult? =
        findAbove(song, LyricsLevel.PLAIN)

    private suspend fun findAbove(song: SongEntity, minLevelExclusive: Int): LyricsFetchResult? =
        withContext(Dispatchers.IO) {
            val settings = settingsRepository.settings.first()
            if (!settings.enableInternet) return@withContext null
            val chain = resolveEffectiveChain(settings, null, null)
            val durationSec = ((song.durationMs ?: 0L) / 1000L).toInt()
            val (best, _) = raceProviderChain(
                chain = chain,
                title = song.title,
                artist = song.artist,
                album = song.album,
                durationSeconds = durationSec,
                videoId = song.videoId,
                isrc = null,
                networkAllowed = true,
                minLevelExclusive = minLevelExclusive,
            )
            if (best == null || best.lrc.isNullOrBlank() || best.level <= minLevelExclusive) {
                return@withContext null
            }
            val tagged = tagWithSource(best.lrc, best.providerId)
            cache.putActive(song.artist, song.title, tagged)
            songDao.updateLyrics(song.id, tagged, song.lyricsOffsetMs)
            best.copy(lrc = tagged)
        }

    fun isReportable(source: String?): Boolean {
        if (source.isNullOrBlank()) return false
        val lower = source.trim().lowercase()
        if (lower in setOf("embedded", "local", "custom_file", "not_found", "user")) return false
        return LyricsProviderInfo.of(source) != null
    }

    private fun launchSilentUpgrade(
        title: String,
        artist: String?,
        album: String?,
        durationSeconds: Int,
        videoId: String?,
        currentLrc: String,
        currentLevel: Int,
        filePath: String?,
        isrc: String?,
        settings: AppSettingsState,
    ) {
        val songKey = cache.keyFor(artist, title)
        if (upgradingJobs.containsKey(songKey)) return

        val job = scope.async {
            runCatching {
                if (!settings.enableInternet) return@runCatching null
                val chain = resolveEffectiveChain(settings, null, null)
                val (upgraded, _) = raceProviderChain(
                    chain = chain,
                    title = title,
                    artist = artist,
                    album = album,
                    durationSeconds = durationSeconds,
                    videoId = videoId,
                    isrc = isrc,
                    networkAllowed = true,
                    minLevelExclusive = currentLevel,
                )
                if (upgraded == null || upgraded.lrc.isNullOrBlank() || upgraded.level <= currentLevel) {
                    return@runCatching null
                }

                val activeNow = cache.getActive(artist, title)
                if (activeNow != null && (cache.isProtected(activeNow) || activeNow != currentLrc)) {
                    return@runCatching null
                }

                val tagged = tagWithSource(upgraded.lrc, upgraded.providerId)
                cache.putActive(artist, title, tagged)

                val dbSong = filePath?.let { songDao.getByPath(it) } ?: songDao.findByTitleAndArtist(title, artist)
                if (dbSong != null && !cache.isProtected(dbSong.lyrics) &&
                    (dbSong.lyrics.isNullOrBlank() || dbSong.lyrics == currentLrc)
                ) {
                    songDao.updateLyrics(dbSong.id, tagged, dbSong.lyricsOffsetMs)
                }

                val result = upgraded.copy(lrc = tagged)
                _backgroundUpgrades.tryEmit(songKey to result)
                result
            }.getOrNull()
        }
        upgradingJobs[songKey] = job
        job.invokeOnCompletion { upgradingJobs.remove(songKey, job) }
    }

    suspend fun fetchWithProvider(
        title: String,
        artist: String?,
        album: String?,
        durationSeconds: Int,
        providerId: String,
        videoId: String? = null,
        pinChoice: Boolean = true,
        filePath: String? = null,
    ): LyricsFetchResult? = withContext(Dispatchers.IO) {
        val settings = settingsRepository.settings.first()
        val res = fetchFromProvider(
            providerId = providerId,
            title = title,
            artist = artist,
            album = album,
            durationSeconds = durationSeconds,
            videoId = videoId,
            networkAllowed = settings.enableInternet,
        )
        if (res.lrc.isNullOrBlank()) return@withContext null

        val tagged = tagWithSource(res.lrc, res.providerId)
        val finalLrc = if (pinChoice) pinUserChoice(tagged) else tagged
        cache.putActive(artist, title, finalLrc, force = true)

        val dbSong = filePath?.let { songDao.getByPath(it) } ?: songDao.findByTitleAndArtist(title, artist)
        if (dbSong != null) {
            songDao.updateLyrics(dbSong.id, finalLrc, dbSong.lyricsOffsetMs)
        }
        res.copy(lrc = finalLrc)
    }

    suspend fun searchManual(
        title: String,
        artist: String?,
        album: String?,
        durationSeconds: Int,
        videoId: String? = null,
        providerIds: List<String>? = null,
    ): List<LyricsFetchResult> = withContext(Dispatchers.IO) {
        val settings = settingsRepository.settings.first()
        val targets = providerIds ?: LyricsProviderRegistry.resolveOrder(
            settings.lyricsProviderOrder,
            settings.lyricsProvider,
        )
        val out = mutableListOf<LyricsFetchResult>()
        for (wave in targets.chunked(WAVE_SIZE)) {
            val hits = coroutineScope {
                wave.map { id ->
                    async {
                        withTimeoutOrNull(WAVE_TIMEOUT_MS) {
                            fetchFromProvider(
                                providerId = id,
                                title = title,
                                artist = artist,
                                album = album,
                                durationSeconds = durationSeconds,
                                videoId = videoId,
                                networkAllowed = settings.enableInternet,
                            )
                        }
                    }
                }.awaitAll().filterNotNull()
            }
            out += hits.filter { !it.lrc.isNullOrBlank() }
        }
        out.sortedWith(compareByDescending<LyricsFetchResult> { it.level }.thenBy { it.providerId })
    }

    fun getCachedProviderResults(artist: String?, title: String): List<LyricsFetchResult> {
        return cache.listCachedProviders(artist, title).map { (id, lrc) ->
            LyricsFetchResult(lrc = lrc, providerId = id, level = LyricsLevel.of(lrc))
        }.sortedByDescending { it.level }
    }

    suspend fun clearWrong(
        title: String,
        artist: String?,
        album: String? = null,
        durationSeconds: Int = 0,
        videoId: String? = null,
        providerId: String? = null,
        filePath: String? = null,
    ): LyricsFetchResult? = withContext(Dispatchers.IO) {
        val songKey = cache.keyFor(artist, title)
        val active = cache.getActiveByKey(songKey)
        val reported = providerId ?: extractSourceTag(active)
        cache.clearWrong(songKey, reported)

        val dbSong = filePath?.let { songDao.getByPath(it) } ?: songDao.findByTitleAndArtist(title, artist)
        if (dbSong != null) {
            songDao.updateLyrics(dbSong.id, null, dbSong.lyricsOffsetMs)
        }

        fetchLyrics(
            title = title,
            artist = artist,
            album = album,
            durationSeconds = durationSeconds,
            videoId = videoId,
            filePath = filePath ?: dbSong?.path,
        )
    }

    suspend fun saveUserEditedLyrics(
        title: String,
        artist: String?,
        rawLyrics: String,
        filePath: String? = null,
    ): String = withContext(Dispatchers.IO) {
        val dbSong = filePath?.let { songDao.getByPath(it) } ?: songDao.findByTitleAndArtist(title, artist)
        val existing = dbSong?.lyrics ?: cache.getActive(artist, title)
        if (!existing.isNullOrBlank()) {
            val prevSrc = extractSourceTag(existing)?.uppercase()
            if (prevSrc != null && LyricsProviderRegistry.byId(prevSrc) != null) {
                val unmarked = existing.replace("\n${LyricsCache.PICKED_TAG}", "")
                cache.putProviderHit(artist, title, prevSrc, unmarked)
            }
        }
        val stripped = LrcLyricsParser.stripTags(rawLyrics).orEmpty()
        val tagged = "${LyricsCache.CUSTOM_FILE_TAG}\n$stripped"
        cache.putActive(artist, title, tagged, force = true)
        if (dbSong != null) {
            songDao.updateLyrics(dbSong.id, tagged, dbSong.lyricsOffsetMs)
        }
        tagged
    }

    suspend fun fetchFromProvider(
        providerId: String,
        title: String,
        artist: String?,
        album: String?,
        durationSeconds: Int,
        videoId: String? = null,
        isrc: String? = null,
        networkAllowed: Boolean = true,
    ): LyricsFetchResult = withContext(Dispatchers.IO) {
        val canonicalId = providerId.uppercase()
        if (cache.isProviderMiss(artist, title, canonicalId)) {
            return@withContext LyricsFetchResult(null, canonicalId, 0)
        }
        cache.getProviderHit(artist, title, canonicalId)?.let { hit ->
            return@withContext LyricsFetchResult(hit, canonicalId, LyricsLevel.of(hit))
        }

        val now = System.currentTimeMillis()
        val cooledUntil = cooldownUntil[canonicalId] ?: 0L
        if (!networkAllowed || now < cooledUntil) {
            return@withContext LyricsFetchResult(null, canonicalId, 0, failed = true)
        }

        val cleanT = LyricsQuery.cleanTitle(title)
        val variants = LyricsQuery.artistVariants(artist)
        var rateLimited = false
        var failed = false

        val raw = runCatching {
            when (canonicalId) {
                "LRC.RED" -> fetchLrcRed(cleanT, variants, durationSeconds, isrc)
                "LYRICSPLUS" -> fetchLyricsPlus(cleanT, variants, durationSeconds)
                "AMLL" -> fetchAmll(cleanT, variants, durationSeconds, isrc)
                "NETEASE" -> fetchNetEase(cleanT, variants, durationSeconds)
                "KUGOU" -> fetchKuGou(cleanT, variants, durationSeconds)
                "MUSIXMATCH" -> fetchMusixmatch(cleanT, variants, durationSeconds, isrc)
                "LYRICIFY" -> fetchLyricify(cleanT, variants, durationSeconds, isrc)
                "BETTERLYRICS" -> fetchBetterLyrics("https://lyrics-api.boidu.dev/getLyrics", title, cleanT, variants.firstOrNull(), album, durationSeconds, isrc)
                "BETTERLYRICS_QQ" -> fetchBetterLyrics("https://lyrics-api.boidu.dev/qq/getLyrics", title, cleanT, variants.firstOrNull(), album, durationSeconds, isrc)
                "SIMPMUSIC" -> if (videoId != null) fetchSimpMusic(videoId, durationSeconds) else null
                "PAXSENIX" -> fetchPaxsenix(cleanT, variants.firstOrNull(), durationSeconds)
                "BINILYRICS" -> fetchBiniLyrics(cleanT, variants.firstOrNull(), album, durationSeconds)
                "UNISON" -> fetchUnison(cleanT, variants.firstOrNull(), album, durationSeconds)
                "LRCLIB" -> fetchLrcLib(cleanT, variants.firstOrNull(), durationSeconds)
                "YTMUSIC" -> if (videoId != null) innerTube.fetchYtMusicLyrics(videoId) else null
                "YT_CAPTIONS" -> if (videoId != null) fetchYtCaptions(videoId) else null
                "GENIUS" -> fetchDdgScraped("genius.com", cleanT, variants.firstOrNull(), ::extractGeniusLyrics)
                "AZLYRICS" -> fetchAzLyrics(cleanT, variants.firstOrNull())
                "LYRICSMINT" -> fetchDdgScraped("lyricsmint.com", cleanT, variants.firstOrNull(), ::extractGenericLyricsDiv)
                "LYRICFIND" -> fetchDdgScraped("lyricfind.com", cleanT, variants.firstOrNull(), ::extractGenericLyricsDiv)
                "LYRICSOVH" -> fetchLyricsOvh(cleanT, variants.firstOrNull())
                else -> null
            }
        }.onFailure { err ->
            failed = true
            if (err.message?.contains("429") == true) rateLimited = true
            recordFailure(canonicalId, rateLimited)
        }.getOrNull()

        if (!raw.isNullOrBlank()) {
            consecutiveFailures.remove(canonicalId)
            cooldownUntil.remove(canonicalId)
            val tagged = tagWithSource(raw, canonicalId)
            cache.putProviderHit(artist, title, canonicalId, tagged)
            LyricsFetchResult(tagged, canonicalId, LyricsLevel.of(tagged))
        } else {
            if (!failed) {
                cache.putProviderMiss(artist, title, canonicalId)
            }
            LyricsFetchResult(null, canonicalId, 0, failed = failed, rateLimited = rateLimited)
        }
    }

    private fun recordFailure(providerId: String, rateLimited: Boolean) {
        if (rateLimited) {
            cooldownUntil[providerId] = System.currentTimeMillis() + 60_000L
            return
        }
        val count = (consecutiveFailures[providerId] ?: 0) + 1
        consecutiveFailures[providerId] = count
        val waitMs = if (count >= 3) 10 * 60_000L else 2 * 60_000L
        cooldownUntil[providerId] = System.currentTimeMillis() + waitMs
    }

    // ---------------------------------------------------------------------
    // Local embedded (Id3SyltReader -> jaudiotagger) + sidecar .lrc / .txt
    // ---------------------------------------------------------------------

    private data class LocalLyricsRead(
        val lrc: String? = null,
        val embeddedIsrc: String? = null,
    )

    private fun readLocalWithTagInfo(filePath: String?): LocalLyricsRead {
        if (filePath.isNullOrBlank() || filePath.startsWith("yt:") || filePath.startsWith("src:")) {
            return LocalLyricsRead()
        }
        val file = File(filePath)
        if (!file.exists() || !file.canRead()) return LocalLyricsRead()

        var untimed: String? = null
        var embeddedIsrc: String? = null

        // 1. Binary ID3 SYLT / SLT frame FIRST for MP3s
        if (file.extension.equals("mp3", ignoreCase = true)) {
            val sylt = Id3SyltReader.readFileAsLrc(file)
            if (!sylt.isNullOrBlank()) {
                val tagged = tagWithSource(sylt, "embedded")
                if (LyricsLevel.of(tagged) >= LyricsLevel.LINE) {
                    return LocalLyricsRead(lrc = tagged)
                }
                untimed = tagged
            }
        }

        // 2. Fallback to jaudiotagger FieldKey.LYRICS (+ read ISRC if available)
        runCatching {
            val audioFile = AudioFileIO.read(file)
            val tag = audioFile.tag
            if (tag != null) {
                embeddedIsrc = tag.getFirst(FieldKey.ISRC)?.trim()?.takeIf { it.isNotEmpty() }
                val raw = tag.getFirst(FieldKey.LYRICS)?.trim()
                if (!raw.isNullOrBlank()) {
                    val tagged = tagWithSource(raw, "embedded")
                    if (LyricsLevel.of(tagged) >= LyricsLevel.LINE) {
                        return LocalLyricsRead(lrc = tagged, embeddedIsrc = embeddedIsrc)
                    }
                    untimed = untimed ?: tagged
                }
            }
        }

        // 3. Sidecar .lrc / .txt in <trackDir>, <trackDir>/lyrics/, and <trackDir>/Lyrics/
        val dir = file.parentFile
        val baseName = file.nameWithoutExtension
        if (dir != null) {
            val candidates = listOf(
                File(dir, "$baseName.lrc"),
                File(dir, "$baseName.txt"),
                File(dir, "lyrics/$baseName.lrc"),
                File(dir, "lyrics/$baseName.txt"),
                File(dir, "Lyrics/$baseName.lrc"),
                File(dir, "Lyrics/$baseName.txt"),
            )
            for (cand in candidates) {
                if (!cand.exists() || !cand.canRead()) continue
                val content = runCatching { cand.readText() }.getOrNull()?.trim()
                if (content.isNullOrBlank()) continue
                val tagged = tagWithSource(content, "local")
                if (LyricsLevel.of(tagged) >= LyricsLevel.LINE) {
                    return LocalLyricsRead(lrc = tagged, embeddedIsrc = embeddedIsrc)
                }
                untimed = untimed ?: tagged
            }
        }

        return LocalLyricsRead(lrc = untimed, embeddedIsrc = embeddedIsrc)
    }

    // ---------------------------------------------------------------------
    // Provider implementations (21 providers)
    // ---------------------------------------------------------------------

    private suspend fun fetchLrcRed(
        title: String,
        artists: List<String>,
        durationSec: Int,
        knownIsrc: String?,
    ): String? {
        val isrcs = linkedSetOf<String>()
        if (!knownIsrc.isNullOrBlank()) isrcs += knownIsrc

        for (a in artists.take(2)) {
            val url = "https://lrc.red/match.json".toHttpUrl().newBuilder()
                .addQueryParameter("track", title)
                .addQueryParameter("artist", a)
                .apply { if (durationSec > 0) addQueryParameter("duration", durationSec.toString()) }
                .build()
            val body = httpGet(url.toString(), looperHeaders) ?: continue
            val hits = runCatching { json.parseToJsonElement(body).jsonObject["hits"]?.jsonArray }.getOrNull() ?: continue
            for (h in hits) {
                val obj = h as? JsonObject ?: continue
                val isrc = obj["isrc"]?.jsonPrimitive?.contentOrNull ?: continue
                val d = obj["duration"]?.jsonPrimitive?.doubleOrNull ?: 0.0
                if (durationSec <= 0 || abs(d - durationSec) <= 4.0) isrcs += isrc
            }
        }
        if (isrcs.isEmpty()) {
            isrcs += musicBrainzIsrc.find(title, artists, durationSec)
        }
        if (isrcs.isEmpty() && artists.isNotEmpty()) {
            val url = "https://lrc.red/search.json".toHttpUrl().newBuilder()
                .addQueryParameter("q", "${artists.first()} $title")
                .build()
            httpGet(url.toString(), looperHeaders)?.let { body ->
                val hits = runCatching { json.parseToJsonElement(body).jsonObject["hits"]?.jsonArray }.getOrNull()
                hits?.forEach { h ->
                    (h as? JsonObject)?.get("isrc")?.jsonPrimitive?.contentOrNull?.let { isrcs += it }
                }
            }
        }
        for (isrc in isrcs.take(4)) {
            val ttml = httpGet("https://lrc.red/s/${encode(isrc)}.ttml", looperHeaders, timeoutMs = 4_000) ?: continue
            val lines = TtmlLyricsParser.parse(ttml)
            if (lines.isNotEmpty()) return TimedLrcWriter.write(lines)
        }
        return null
    }

    private fun fetchLyricsPlus(title: String, artists: List<String>, durationSec: Int): String? {
        val mirrors = listOf("https://lyricsplus.binimum.org", "https://lyricsplus.prjktla.workers.dev")
        var lineFallback: String? = null
        for (a in artists.take(3)) {
            for (base in mirrors) {
                val url = "$base/v2/lyrics/get".toHttpUrl().newBuilder()
                    .addQueryParameter("title", title)
                    .addQueryParameter("artist", a)
                    .apply { if (durationSec > 0) addQueryParameter("duration", durationSec.toString()) }
                    .build()
                val body = httpGet(url.toString(), looperHeaders, timeoutMs = 6_000) ?: continue
                val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: continue
                val parsed = KpoeLyricsParser.parse(root)
                if (parsed.isEmpty()) continue
                val out = TimedLrcWriter.write(parsed)
                if (parsed.any { it.hasWordTiming }) return out
                if (lineFallback == null) lineFallback = out
            }
        }
        return lineFallback
    }

    private suspend fun fetchAmll(
        title: String,
        artists: List<String>,
        durationSec: Int,
        knownIsrc: String?,
    ): String? {
        val isrcs = if (!knownIsrc.isNullOrBlank()) listOf(knownIsrc) else musicBrainzIsrc.find(title, artists, durationSec)
        for (a in artists.take(2)) {
            val searchUrl = "https://api.amll.dev/v1/lyrics/search".toHttpUrl().newBuilder()
                .addQueryParameter("musicName", title)
                .addQueryParameter("artistName", a)
                .build()
            val body = httpGet(searchUrl.toString(), looperHeaders) ?: continue
            val items = runCatching {
                json.parseToJsonElement(body).jsonObject["data"]?.jsonObject?.get("items")?.jsonArray
            }.getOrNull() ?: continue
            for (item in items.take(3)) {
                val obj = item as? JsonObject ?: continue
                val itemTitles = (obj["musicNames"] as? JsonArray)
                    ?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty()
                val itemArtists = (obj["artistNames"] as? JsonArray)
                    ?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty()
                val itemIsrc = obj["isrc"]?.jsonPrimitive?.contentOrNull
                val isrcMatch = itemIsrc != null && isrcs.any { it.equals(itemIsrc, ignoreCase = true) }
                val metaMatch = itemTitles.isEmpty() || itemTitles.any {
                    LyricsQuery.sameSong(title, artists.firstOrNull(), it, itemArtists)
                }
                if (!isrcMatch && !metaMatch) continue

                val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: continue
                val getUrl = "https://api.amll.dev/v1/lyrics/get".toHttpUrl().newBuilder()
                    .addQueryParameter("id", id)
                    .addQueryParameter("format", "ttml")
                    .build()
                val ttmlBody = httpGet(getUrl.toString(), looperHeaders) ?: continue
                val ttml = runCatching {
                    json.parseToJsonElement(ttmlBody).jsonObject["data"]?.jsonObject?.get("lyrics")?.jsonPrimitive?.contentOrNull
                }.getOrNull() ?: continue
                val lines = TtmlLyricsParser.parse(ttml)
                if (lines.isNotEmpty() && TimedLrcWriter.fitsDuration(lines, durationSec)) {
                    return TimedLrcWriter.write(lines)
                }
            }
            if (items.isNotEmpty()) break
        }
        return null
    }

    private fun fetchNetEase(title: String, artists: List<String>, durationSec: Int): String? {
        val headers = browserHeaders + ("Referer" to "https://music.163.com/")
        val q = listOfNotNull(artists.lastOrNull(), title).joinToString(" ")
        val searchUrl = "https://music.163.com/api/cloudsearch/pc".toHttpUrl().newBuilder()
            .addQueryParameter("s", q)
            .addQueryParameter("type", "1")
            .addQueryParameter("limit", "10")
            .build()
        val body = httpGet(searchUrl.toString(), headers) ?: return null
        val songs = runCatching {
            json.parseToJsonElement(body).jsonObject["result"]?.jsonObject?.get("songs")?.jsonArray
        }.getOrNull() ?: return null

        val matches = songs.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val name = obj["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val ar = (obj["ar"] as? JsonArray)?.mapNotNull { (it as? JsonObject)?.get("name")?.jsonPrimitive?.contentOrNull }.orEmpty()
            val dtSec = (obj["dt"]?.jsonPrimitive?.doubleOrNull ?: 0.0) / 1000.0
            val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            if (LyricsQuery.sameSong(title, artists.firstOrNull(), name, ar) &&
                LyricsQuery.sameLength(dtSec, durationSec, 4)
            ) id else null
        }.take(2)

        for (id in matches) {
            val lrcUrl = "https://music.163.com/api/song/lyric?id=$id&lv=1&yv=1&tv=1&rv=1"
            val lrcBody = httpGet(lrcUrl, headers) ?: continue
            val root = runCatching { json.parseToJsonElement(lrcBody).jsonObject }.getOrNull() ?: continue
            val yrc = (root["yrc"] as? JsonObject)?.get("lyric")?.jsonPrimitive?.contentOrNull
            if (!yrc.isNullOrBlank()) {
                val lines = TimedLrcWriter.withoutCreditLines(KrcLyricsParser.parseYrc(yrc), title)
                if (lines.isNotEmpty()) return TimedLrcWriter.write(lines)
            }
            val lrc = (root["lrc"] as? JsonObject)?.get("lyric")?.jsonPrimitive?.contentOrNull
            if (!lrc.isNullOrBlank()) return lrc
        }
        return null
    }

    private fun fetchKuGou(title: String, artists: List<String>, durationSec: Int): String? {
        val q = listOfNotNull(artists.lastOrNull(), title).joinToString(" ")
        val searchUrl = "https://mobiles.kugou.com/api/v3/search/song".toHttpUrl().newBuilder()
            .addQueryParameter("version", "10000")
            .addQueryParameter("plat", "0")
            .addQueryParameter("correct", "1")
            .addQueryParameter("pagesize", "10")
            .addQueryParameter("keyword", q)
            .build()
        val body = httpGet(searchUrl.toString(), browserHeaders) ?: return null
        val info = runCatching {
            json.parseToJsonElement(body).jsonObject["data"]?.jsonObject?.get("info")?.jsonArray
        }.getOrNull() ?: return null

        val hashes = info.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val songName = obj["songname"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val singer = obj["singername"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val dur = obj["duration"]?.jsonPrimitive?.doubleOrNull ?: 0.0
            val hash = obj["hash"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            if (LyricsQuery.sameSong(title, artists.firstOrNull(), songName, listOf(singer)) &&
                LyricsQuery.sameLength(dur, durationSec, 4)
            ) hash else null
        }.take(2)

        for (hash in hashes) {
            val candUrl = "https://lyrics.kugou.com/search?ver=1&man=yes&client=mobi&hash=$hash"
            val candBody = httpGet(candUrl, browserHeaders) ?: continue
            val candidates = runCatching {
                json.parseToJsonElement(candBody).jsonObject["candidates"]?.jsonArray
            }.getOrNull() ?: continue
            for (cand in candidates.take(2)) {
                val cObj = cand as? JsonObject ?: continue
                val id = cObj["id"]?.jsonPrimitive?.contentOrNull ?: continue
                val key = cObj["accesskey"]?.jsonPrimitive?.contentOrNull ?: continue
                val dlUrl = "https://lyrics.kugou.com/download?ver=1&client=pc&fmt=krc&charset=utf8&id=$id&accesskey=$key"
                val dlBody = httpGet(dlUrl, browserHeaders) ?: continue
                val contentB64 = runCatching {
                    json.parseToJsonElement(dlBody).jsonObject["content"]?.jsonPrimitive?.contentOrNull
                }.getOrNull() ?: continue
                val decoded = KrcLyricsParser.decodeKrcBase64(contentB64) ?: continue
                val lines = TimedLrcWriter.withoutCreditLines(KrcLyricsParser.parseKrc(decoded), title)
                if (lines.isNotEmpty()) return TimedLrcWriter.write(lines)
            }
        }
        return null
    }

    private suspend fun fetchMusixmatch(
        title: String,
        artists: List<String>,
        durationSec: Int,
        knownIsrc: String?,
    ): String? {
        if (System.currentTimeMillis() < mxmPausedUntilMs) return null
        val headers = mapOf(
            "User-Agent" to "Dalvik/2.1.0 (Linux; U; Android 14)",
            "Cookie" to "AWSELB=0; AWSELBCORS=0",
            "Accept" to "application/json",
        )
        val token = mxmToken ?: run {
            val body = mxmCall("token.get", mapOf("user_language" to "en"), headers) ?: return null
            val t = runCatching {
                json.parseToJsonElement(body).jsonObject["message"]?.jsonObject?.get("body")
                    ?.jsonObject?.get("user_token")?.jsonPrimitive?.contentOrNull
            }.getOrNull()
            if (t.isNullOrBlank()) {
                mxmPausedUntilMs = System.currentTimeMillis() + 10 * 60_000L
                return null
            }
            mxmToken = t
            t
        }

        // Try exact ISRC lookup first (embedded ISRC or MusicBrainz)
        val isrcs = if (!knownIsrc.isNullOrBlank()) listOf(knownIsrc) else musicBrainzIsrc.find(title, artists, durationSec)
        var trackId: String? = null
        for (isrc in isrcs.take(2)) {
            val byIsrcBody = mxmCall("track.get", mapOf("track_isrc" to isrc, "usertoken" to token), headers) ?: continue
            val tr = runCatching {
                json.parseToJsonElement(byIsrcBody).jsonObject["message"]?.jsonObject?.get("body")
                    ?.jsonObject?.get("track")?.jsonObject
            }.getOrNull()
            val id = tr?.get("track_id")?.jsonPrimitive?.contentOrNull
            if (!id.isNullOrBlank()) {
                trackId = id
                break
            }
        }

        if (trackId == null) {
            val searchParams = buildMap {
                put("page_size", "10")
                put("page", "1")
                put("s_track_rating", "desc")
                put("q_track", title)
                artists.lastOrNull()?.let { put("q_artist", it) }
                if (durationSec > 0) put("q_duration", durationSec.toString())
                put("usertoken", token)
            }
            val searchBody = mxmCall("track.search", searchParams, headers) ?: return null
            val tracks = runCatching {
                json.parseToJsonElement(searchBody).jsonObject["message"]?.jsonObject?.get("body")
                    ?.jsonObject?.get("track_list")?.jsonArray
            }.getOrNull() ?: return null

            trackId = tracks.firstNotNullOfOrNull { el ->
                val tr = (el as? JsonObject)?.get("track") as? JsonObject ?: return@firstNotNullOfOrNull null
                val name = tr["track_name"]?.jsonPrimitive?.contentOrNull ?: return@firstNotNullOfOrNull null
                val ar = tr["artist_name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val len = tr["track_length"]?.jsonPrimitive?.doubleOrNull ?: 0.0
                if (LyricsQuery.sameSong(title, artists.firstOrNull(), name, listOf(ar)) &&
                    LyricsQuery.sameLength(len, durationSec, 4)
                ) tr["track_id"]?.jsonPrimitive?.contentOrNull else null
            } ?: return null
        }

        val macroBody = mxmCall(
            "macro.subtitles.get",
            mapOf(
                "namespace" to "lyrics_richsynched",
                "optional_calls" to "track.richsync",
                "subtitle_format" to "lrc",
                "track_id" to trackId,
                "f_subtitle_length_max_deviation" to "40",
                "usertoken" to token,
            ),
            headers,
        ) ?: return null

        val calls = runCatching {
            json.parseToJsonElement(macroBody).jsonObject["message"]?.jsonObject?.get("body")
                ?.jsonObject?.get("macro_calls")?.jsonObject
        }.getOrNull() ?: return null

        val richBody = (calls["track.richsync.get"] as? JsonObject)
            ?.get("message")?.jsonObject?.get("body")?.jsonObject?.get("richsync")?.jsonObject
            ?.get("richsync_body")?.jsonPrimitive?.contentOrNull
        if (!richBody.isNullOrBlank()) {
            val lines = RichsyncLyricsParser.parse(richBody, json)
            if (lines.isNotEmpty()) return TimedLrcWriter.write(lines)
        }
        val subBody = (calls["track.subtitles.get"] as? JsonObject)
            ?.get("message")?.jsonObject?.get("body")?.jsonObject?.get("subtitle_list")?.jsonArray
            ?.firstOrNull()?.jsonObject?.get("subtitle")?.jsonObject?.get("subtitle_body")?.jsonPrimitive?.contentOrNull
        if (!subBody.isNullOrBlank()) return subBody
        return (calls["track.lyrics.get"] as? JsonObject)
            ?.get("message")?.jsonObject?.get("body")?.jsonObject?.get("lyrics")?.jsonObject
            ?.get("lyrics_body")?.jsonPrimitive?.contentOrNull
    }

    private suspend fun mxmCall(method: String, params: Map<String, String>, headers: Map<String, String>): String? {
        mxmMutex.withLock {
            val wait = 500L - (System.currentTimeMillis() - lastMxmCallMs)
            if (wait > 0) delay(wait)
            lastMxmCallMs = System.currentTimeMillis()
        }
        val builder = "https://apic.musixmatch.com/ws/1.1/$method".toHttpUrl().newBuilder()
            .addQueryParameter("format", "json")
            .addQueryParameter("app_id", "android-player-v1.0")
            .addQueryParameter("t", System.currentTimeMillis().toString())
        params.forEach { (k, v) -> builder.addQueryParameter(k, v) }
        val body = httpGet(builder.build().toString(), headers) ?: return null
        val statusCode = runCatching {
            json.parseToJsonElement(body).jsonObject["message"]?.jsonObject?.get("header")
                ?.jsonObject?.get("status_code")?.jsonPrimitive?.intOrNull
        }.getOrNull()
        if (statusCode == 401) {
            mxmToken = null
            mxmPausedUntilMs = System.currentTimeMillis() + 10 * 60_000L
            return null
        }
        return if (statusCode == 200 || statusCode == null) body else null
    }

    private suspend fun fetchLyricify(
        title: String,
        artists: List<String>,
        durationSec: Int,
        knownIsrc: String?,
    ): String? {
        val isrcs = linkedSetOf<String>()
        if (!knownIsrc.isNullOrBlank()) isrcs += knownIsrc
        isrcs += musicBrainzIsrc.find(title, artists, durationSec)
        if (isrcs.isEmpty() && artists.isNotEmpty()) {
            val payload = """{"name":${jsonQuote(title)},"artist":${jsonQuote(artists.last())}}"""
            val resp = httpPostJson("https://api.credits.fm/v1/resolve/track", payload, looperHeaders, timeoutMs = 12_000)
            if (resp != null) {
                val obj = runCatching { json.parseToJsonElement(resp).jsonObject }.getOrNull()
                if (obj?.get("match_status")?.jsonPrimitive?.contentOrNull == "matched") {
                    obj["isrc"]?.jsonPrimitive?.contentOrNull?.let { isrcs += it }
                }
            }
        }
        for (isrc in isrcs.take(3)) {
            val b64Isrc = Base64.encodeToString(isrc.toByteArray(), Base64.NO_WRAP)
            val user = "user${Random.nextInt(100_000, 999_999)}"
            val url = "https://api.lyricify.app/lyrics/get/mobile/new".toHttpUrl().newBuilder()
                .addQueryParameter("username", user)
                .addQueryParameter("isrc", b64Isrc)
                .build()
            val body = httpGet(url.toString(), browserHeaders) ?: continue
            val obj = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: continue
            val text = obj["text"]?.jsonPrimitive?.contentOrNull ?: continue
            val offset = obj["offset"]?.jsonPrimitive?.intOrNull?.toLong() ?: 0L
            val lines = TimedLrcWriter.withoutCreditLines(LyricifyLyricsParser.parse(text, offset), title)
            if (lines.isNotEmpty() && TimedLrcWriter.fitsDuration(lines, durationSec)) {
                return TimedLrcWriter.write(lines)
            }
        }
        return null
    }

    private suspend fun fetchBetterLyrics(
        endpoint: String,
        rawTitle: String,
        cleanTitle: String,
        artist: String?,
        album: String?,
        durationSec: Int,
        knownIsrc: String?,
    ): String? {
        val cleanA = artist?.trim().orEmpty()
        val isrc = knownIsrc ?: if (cleanA.isNotEmpty()) {
            musicBrainzIsrc.find(cleanTitle, listOf(cleanA), durationSec).firstOrNull()
        } else null

        val attempts = buildList {
            add(
                buildMap {
                    put("s", rawTitle.trim())
                    if (cleanA.isNotEmpty()) put("a", cleanA)
                    if (!album.isNullOrBlank()) put("al", album.trim())
                    if (durationSec > 0) put("d", durationSec.toString())
                    if (!isrc.isNullOrBlank()) put("isrc", isrc)
                }
            )
            if (cleanTitle != rawTitle.trim()) {
                add(
                    buildMap {
                        put("s", cleanTitle)
                        if (cleanA.isNotEmpty()) put("a", cleanA)
                        if (!album.isNullOrBlank()) put("al", album.trim())
                        if (durationSec > 0) put("d", durationSec.toString())
                        if (!isrc.isNullOrBlank()) put("isrc", isrc)
                    }
                )
            }
            add(
                buildMap {
                    put("s", cleanTitle)
                    if (cleanA.isNotEmpty()) put("a", cleanA)
                    if (!album.isNullOrBlank()) put("al", album.trim())
                }
            )
            add(mapOf("s" to cleanTitle))
        }

        for (params in attempts) {
            if (params["s"].isNullOrBlank()) continue
            val builder = endpoint.toHttpUrl().newBuilder()
            params.forEach { (k, v) -> builder.addQueryParameter(k, v) }
            val body = httpGet(builder.build().toString(), looperHeaders, timeoutMs = 10_000) ?: continue
            var respDur: Double? = null
            val ttml = if (body.trimStart().startsWith("<")) body else {
                val obj = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: continue
                respDur = (obj["duration"] ?: obj["d"])?.jsonPrimitive?.doubleOrNull
                obj["ttml"]?.jsonPrimitive?.contentOrNull
                    ?: obj["lyrics"]?.jsonPrimitive?.contentOrNull
                    ?: (obj["data"] as? JsonObject)?.get("ttml")?.jsonPrimitive?.contentOrNull
            }
            if (ttml.isNullOrBlank()) continue
            if (durationSec > 0 && respDur != null && abs(respDur - durationSec) > 10.0) continue

            val lines = if (ttml.contains("<QrcInfos", ignoreCase = true) || ttml.contains("LyricContent=", ignoreCase = true)) {
                QrcLyricsParser.parse(ttml)
            } else {
                TtmlLyricsParser.parse(ttml)
            }
            if (lines.isNotEmpty() && TimedLrcWriter.fitsDuration(lines, durationSec + 10)) {
                return TimedLrcWriter.write(lines)
            }
        }
        return null
    }

    private fun fetchSimpMusic(videoId: String, durationSec: Int): String? {
        val body = httpGet("https://api-lyrics.simpmusic.org/v1/$videoId", looperHeaders, timeoutMs = 8_000) ?: return null
        val items = runCatching { json.parseToJsonElement(body).jsonObject["data"]?.jsonArray }.getOrNull() ?: return null
        val match = items.mapNotNull { it as? JsonObject }
            .filter {
                val d = it["duration"]?.jsonPrimitive?.doubleOrNull ?: 0.0
                durationSec <= 0 || abs(d - durationSec) <= 10.0
            }
            .minByOrNull { abs((it["duration"]?.jsonPrimitive?.doubleOrNull ?: 0.0) - durationSec) }
            ?: return null

        val rich = match["richSyncLyrics"]?.jsonPrimitive?.contentOrNull
        if (!rich.isNullOrBlank()) {
            val richLines = RichsyncLyricsParser.parse(rich, json)
            if (richLines.isNotEmpty()) return TimedLrcWriter.write(richLines)
            val ttmlLines = TtmlLyricsParser.parse(rich)
            if (ttmlLines.isNotEmpty()) return TimedLrcWriter.write(ttmlLines)
            if (rich.contains("[00:")) return rich
        }
        return match["syncedLyrics"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: match["plainLyrics"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
    }

    private suspend fun fetchPaxsenix(title: String, artist: String?, durationSec: Int): String? {
        val jwt = appleWebToken.getToken() ?: return null
        val term = listOfNotNull(title, artist).joinToString(" ")
        val searchUrl = "https://amp-api.music.apple.com/v1/catalog/us/search".toHttpUrl().newBuilder()
            .addQueryParameter("term", term)
            .addQueryParameter("types", "songs")
            .addQueryParameter("limit", "10")
            .build()
        val appleHeaders = mapOf(
            "Authorization" to "Bearer $jwt",
            "Origin" to "https://music.apple.com",
            "Referer" to "https://music.apple.com/",
            "Accept" to "application/json",
        )
        val searchBody = try {
            httpGet(searchUrl.toString(), appleHeaders)
        } catch (e: IllegalStateException) {
            if (e.message?.contains("401") == true || e.message?.contains("403") == true) {
                appleWebToken.invalidate()
            }
            throw e
        } ?: return null

        val songs = runCatching {
            json.parseToJsonElement(searchBody).jsonObject["results"]?.jsonObject?.get("songs")
                ?.jsonObject?.get("data")?.jsonArray
        }.getOrNull() ?: return null

        val appleId = songs.firstNotNullOfOrNull { el ->
            val obj = el as? JsonObject ?: return@firstNotNullOfOrNull null
            val attr = obj["attributes"] as? JsonObject ?: return@firstNotNullOfOrNull null
            val name = attr["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val ar = attr["artistName"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val durSec = (attr["durationInMillis"]?.jsonPrimitive?.doubleOrNull ?: 0.0) / 1000.0
            if (LyricsQuery.sameSong(title, artist, name, listOf(ar)) &&
                LyricsQuery.sameLength(durSec, durationSec, 10)
            ) obj["id"]?.jsonPrimitive?.contentOrNull else null
        } ?: return null

        val body = httpGet("https://lyrics.paxsenix.org/apple-music/lyrics?id=$appleId", looperHeaders, timeoutMs = 10_000) ?: return null
        val obj = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return null
        val ttml = obj["ttmlContent"]?.jsonPrimitive?.contentOrNull ?: obj["ttml"]?.jsonPrimitive?.contentOrNull
        if (!ttml.isNullOrBlank()) {
            val lines = TtmlLyricsParser.parse(ttml)
            if (lines.isNotEmpty() && TimedLrcWriter.fitsDuration(lines, durationSec + 10)) {
                return TimedLrcWriter.write(lines)
            }
        }
        return obj["elrcMultiPerson"]?.jsonPrimitive?.contentOrNull
            ?: obj["elrc"]?.jsonPrimitive?.contentOrNull
            ?: obj["plainLyrics"]?.jsonPrimitive?.contentOrNull
    }

    private fun fetchBiniLyrics(title: String, artist: String?, album: String?, durationSec: Int): String? {
        val builder = "https://lyrics-api.binimum.org/".toHttpUrl().newBuilder()
            .addQueryParameter("track", title)
        if (!artist.isNullOrBlank()) builder.addQueryParameter("artist", artist)
        if (!album.isNullOrBlank()) builder.addQueryParameter("album", album)
        if (durationSec > 0) builder.addQueryParameter("duration", durationSec.toString())
        val body = httpGet(builder.build().toString(), looperHeaders, timeoutMs = 10_000) ?: return null
        val element = runCatching { json.parseToJsonElement(body) }.getOrNull() ?: return null
        val arr = (element as? JsonArray) ?: (element as? JsonObject)?.get("results")?.jsonArray ?: return null
        val url = arr.firstNotNullOfOrNull { el ->
            val obj = el as? JsonObject ?: return@firstNotNullOfOrNull null
            val d = obj["duration"]?.jsonPrimitive?.doubleOrNull ?: 0.0
            if (durationSec <= 0 || abs(d - durationSec) <= 10.0) {
                obj["lyricsUrl"]?.jsonPrimitive?.contentOrNull
            } else null
        } ?: return null
        val ttml = httpGet(url, looperHeaders, timeoutMs = 10_000) ?: return null
        val lines = TtmlLyricsParser.parse(ttml)
        return if (lines.isNotEmpty() && TimedLrcWriter.fitsDuration(lines, durationSec + 10)) {
            TimedLrcWriter.write(lines)
        } else null
    }

    private fun fetchUnison(title: String, artist: String?, album: String?, durationSec: Int): String? {
        val builder = "https://unison.boidu.dev/lyrics".toHttpUrl().newBuilder()
            .addQueryParameter("song", title)
        if (!artist.isNullOrBlank()) builder.addQueryParameter("artist", artist)
        if (!album.isNullOrBlank()) builder.addQueryParameter("album", album)
        if (durationSec > 0) builder.addQueryParameter("duration", durationSec.toString())
        val body = httpGet(builder.build().toString(), looperHeaders, timeoutMs = 10_000) ?: return null
        val data = runCatching { json.parseToJsonElement(body).jsonObject["data"]?.jsonObject }.getOrNull() ?: return null
        val raw = data["lyrics"]?.jsonPrimitive?.contentOrNull?.trim() ?: return null
        val fmt = data["format"]?.jsonPrimitive?.contentOrNull.orEmpty()
        return if (fmt.contains("ttml", ignoreCase = true) || raw.contains("<tt")) {
            val lines = TtmlLyricsParser.parse(raw)
            if (lines.isNotEmpty() && TimedLrcWriter.fitsDuration(lines, durationSec + 10)) {
                TimedLrcWriter.write(lines)
            } else null
        } else raw
    }

    private fun fetchLrcLib(title: String, artist: String?, durationSec: Int): String? {
        if (!artist.isNullOrBlank()) {
            val url = "https://lrclib.net/api/get".toHttpUrl().newBuilder()
                .addQueryParameter("track_name", title)
                .addQueryParameter("artist_name", artist)
                .apply { if (durationSec > 0) addQueryParameter("duration", durationSec.toString()) }
                .build()
            httpGet(url.toString(), looperHeaders, timeoutMs = 4_000)?.let { body ->
                val obj = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
                val synced = obj?.get("syncedLyrics")?.jsonPrimitive?.contentOrNull
                if (!synced.isNullOrBlank()) return synced
                val plain = obj?.get("plainLyrics")?.jsonPrimitive?.contentOrNull
                if (!plain.isNullOrBlank()) return plain
            }
        }
        val searchUrl = "https://lrclib.net/api/search".toHttpUrl().newBuilder()
            .addQueryParameter("q", listOfNotNull(artist, title).joinToString(" "))
            .build()
        val listBody = httpGet(searchUrl.toString(), looperHeaders, timeoutMs = 4_000) ?: return null
        val arr = runCatching { json.parseToJsonElement(listBody).jsonArray }.getOrNull() ?: return null
        for (el in arr) {
            val obj = el as? JsonObject ?: continue
            val d = obj["duration"]?.jsonPrimitive?.doubleOrNull ?: 0.0
            val synced = obj["syncedLyrics"]?.jsonPrimitive?.contentOrNull
            if (!synced.isNullOrBlank() && (durationSec <= 0 || abs(d - durationSec) <= 3.0)) return synced
        }
        return arr.firstOrNull()?.let { (it as? JsonObject)?.get("plainLyrics")?.jsonPrimitive?.contentOrNull }
    }

    private suspend fun fetchYtCaptions(videoId: String): String? {
        val player = innerTube.playerPost(
            videoId = videoId,
            client = InnerTubeClients.ios,
            visitorData = innerTube.getVisitorId(),
        ) ?: return null
        val tracks = (player["captions"] as? JsonObject)
            ?.get("playerCaptionsTracklistRenderer")?.jsonObject
            ?.get("captionTracks")?.jsonArray ?: return null
        val picked = tracks.mapNotNull { it as? JsonObject }
            .filter { it["kind"]?.jsonPrimitive?.contentOrNull != "asr" }
            .sortedByDescending {
                val lang = it["languageCode"]?.jsonPrimitive?.contentOrNull.orEmpty()
                lang.startsWith("en")
            }
            .firstOrNull() ?: return null
        val baseUrl = picked["baseUrl"]?.jsonPrimitive?.contentOrNull ?: return null
        val json3 = httpGet("$baseUrl&fmt=json3", looperHeaders, timeoutMs = 8_000) ?: return null
        val events = runCatching { json.parseToJsonElement(json3).jsonObject["events"]?.jsonArray }.getOrNull() ?: return null
        val lines = events.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val startMs = obj["tStartMs"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: return@mapNotNull null
            val text = (obj["segs"] as? JsonArray)?.mapNotNull {
                (it as? JsonObject)?.get("utf8")?.jsonPrimitive?.contentOrNull
            }?.joinToString("")?.replace("\n", " ")?.trim() ?: return@mapNotNull null
            if (text.isBlank()) null else "${TimedLrcWriter.formatTimestamp(startMs)}$text"
        }
        return if (lines.isNotEmpty()) lines.joinToString("\n") else null
    }

    private fun fetchAzLyrics(title: String, artist: String?): String? {
        if (!artist.isNullOrBlank()) {
            val a = artist.lowercase().replace(Regex("[^a-z0-9]"), "")
            val t = title.lowercase().replace(Regex("[^a-z0-9]"), "")
            if (a.isNotEmpty() && t.isNotEmpty()) {
                val html = httpGet("https://www.azlyrics.com/lyrics/$a/$t.html", firefoxHeaders, timeoutMs = 3_000)
                val extracted = html?.let(::extractAzLyrics)
                if (!extracted.isNullOrBlank()) return extracted
            }
        }
        return fetchDdgScraped("azlyrics.com", title, artist, ::extractAzLyrics)
    }

    private fun fetchDdgScraped(
        domain: String,
        title: String,
        artist: String?,
        extractor: (String) -> String?,
    ): String? {
        val q = "site:$domain ${artist.orEmpty()} $title".trim()
        val ddgUrl = "https://html.duckduckgo.com/html/?q=${encode(q)}"
        val ddgHtml = httpGet(ddgUrl, firefoxHeaders, timeoutMs = 4_000) ?: return null
        val rawLink = Regex("""href="([^"]*${Regex.escape(domain)}[^"]*)"""").find(ddgHtml)?.groupValues?.get(1)
            ?: Regex("""https?://[^"&\s]*${Regex.escape(domain)}[^"&\s]*""").find(ddgHtml)?.value
            ?: return null
        val resolvedUrl = resolveDdgRedirect(rawLink)
        val pageHtml = httpGet(resolvedUrl, firefoxHeaders, timeoutMs = 4_000) ?: return null
        return extractor(pageHtml)
    }

    private fun resolveDdgRedirect(raw: String): String {
        val url = if (raw.startsWith("//")) "https:$raw" else raw
        if (!url.contains("uddg=")) return url
        val m = Regex("""[?&]uddg=([^&]+)""").find(url) ?: return url
        return runCatching { URLDecoder.decode(m.groupValues[1], "UTF-8") }.getOrDefault(url)
    }

    private fun extractGeniusLyrics(html: String): String? {
        val matches = Regex("""<div[^>]*data-lyrics-container="true"[^>]*>(.*?)</div>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
            .findAll(html)
            .map { cleanHtml(it.groupValues[1]) }
            .filter { it.isNotBlank() }
            .toList()
        return if (matches.isNotEmpty()) matches.joinToString("\n") else null
    }

    private fun extractAzLyrics(html: String): String? {
        val m = Regex("""<!-- Usage of azlyrics\.com content.*?-->(.*?)</div>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
            .find(html) ?: return null
        return cleanHtml(m.groupValues[1]).takeIf { it.isNotBlank() }
    }

    private fun extractGenericLyricsDiv(html: String): String? {
        val m = Regex("""<div[^>]*class="[^"]*(?:lf-lyrics|lyric-text|lyrics-body|lyric-body|text-base)[^"]*"[^>]*>(.*?)</div>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
            .find(html) ?: return null
        return cleanHtml(m.groupValues[1]).takeIf { it.isNotBlank() }
    }

    private fun cleanHtml(raw: String): String =
        raw.replace(Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("""</p>""", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("""<[^>]+>"""), "")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#x27;", "'")
            .replace("&#39;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .lines()
            .joinToString("\n") { it.trim() }
            .trim()

    private fun fetchLyricsOvh(title: String, artist: String?): String? {
        if (artist.isNullOrBlank()) return null
        val url = "https://api.lyrics.ovh/v1/${encode(artist)}/${encode(title)}"
        val body = httpGet(url, looperHeaders, timeoutMs = 5_000) ?: return null
        return runCatching {
            json.parseToJsonElement(body).jsonObject["lyrics"]?.jsonPrimitive?.contentOrNull?.trim()
        }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    private fun httpGet(url: String, headers: Map<String, String>, timeoutMs: Long = 8_000): String? {
        val client = http.newBuilder().callTimeout(timeoutMs, TimeUnit.MILLISECONDS).build()
        val req = Request.Builder().url(url).apply {
            headers.forEach { (k, v) -> header(k, v) }
        }.build()
        return client.newCall(req).execute().use { resp ->
            if (resp.code == 429 || resp.code == 403 || resp.code == 401 || resp.code >= 500) {
                throw IllegalStateException("HTTP ${resp.code}")
            }
            if (!resp.isSuccessful) null else resp.body?.string()
        }
    }

    private fun httpPostJson(url: String, bodyJson: String, headers: Map<String, String>, timeoutMs: Long = 10_000): String? {
        val client = http.newBuilder().callTimeout(timeoutMs, TimeUnit.MILLISECONDS).build()
        val req = Request.Builder()
            .url(url)
            .post(bodyJson.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .apply { headers.forEach { (k, v) -> header(k, v) } }
            .build()
        return client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) null else resp.body?.string()
        }
    }

    private fun tagWithSource(raw: String, sourceId: String): String {
        val trimmed = raw.trim()
        return if (trimmed.startsWith("[source:", ignoreCase = true)) {
            trimmed
        } else {
            "[source:${sourceId.lowercase()}]\n$trimmed"
        }
    }

    private fun pinUserChoice(lrc: String): String =
        if (lrc.contains(LyricsCache.PICKED_TAG)) lrc else "$lrc\n${LyricsCache.PICKED_TAG}"

    private fun extractSourceTag(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        return Regex("""^\[source:([^\]]+)]""", RegexOption.IGNORE_CASE).find(raw.trimStart())
            ?.groupValues?.get(1)?.trim()
    }

    private fun isInstrumentalTitle(title: String): Boolean {
        val cleaned = LyricsQuery.cleanTitle(title)
        return INSTRUMENTAL_TITLE_REGEX.containsMatchIn(cleaned)
    }

    private fun encode(s: String): String = URLEncoder.encode(s, "UTF-8").replace("+", "%20")
    private fun jsonQuote(s: String): String = "\"${s.replace("\\", "\\\\").replace("\"", "\\\"")}\""

    companion object {
        private const val WAVE_SIZE = 4
        private const val WAVE_TIMEOUT_MS = 6_000L
        private const val GRACE_DEFAULT_MS = 5_000L
        private const val GRACE_WORD_MS = 2_000L
        private const val NOT_FOUND_TAG = "[source:not_found]"
        private val INSTRUMENTAL_TITLE_REGEX = Regex(
            """\b(instrumental|karaoke|backing track|inst\.?)\b""",
            RegexOption.IGNORE_CASE,
        )
    }
}
