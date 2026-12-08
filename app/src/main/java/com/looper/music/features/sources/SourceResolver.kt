package com.looper.music.features.sources

import com.looper.music.core.defaults.SourceQuality
import com.looper.music.data.db.SongEntity
import com.looper.music.data.settings.SettingsRepository
import com.looper.music.features.online.OnlinePlayback
import com.looper.music.features.online.PlayableSource
import com.looper.music.features.online.StreamResolver
import com.looper.music.features.online.StreamUnavailableException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

data class AlternativeSourceHit(
    val configId: String,
    val label: String,
    val stream: SourceStream,
)

private data class ChosenStream(
    val stream: SourceStream,
    val atMs: Long,
    val tierKey: String,
)

/**
 * Resolves `yt:` and `src:` songs across ordered [MusicSource]s:
 * - [forYouTube]: local twin -> [SourceCache] -> enabled sources beating YouTube
 *   (`isLossless == true || kbps > 256`, skipped on metered mobile cap) -> [OnlinePlayback] fallback.
 *   Caches after 15s (skipping Monochrome).
 * - [forSource]: local twin -> [SourceCache] -> pinned source -> cross-source failover.
 */
@Singleton
class SourceResolver @Inject constructor(
    private val registry: SourceRegistry,
    private val sourceCache: SourceCache,
    private val onlinePlayback: OnlinePlayback,
    private val streamResolver: StreamResolver,
    private val settingsRepository: SettingsRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val choices = ConcurrentHashMap<String, ChosenStream>()
    private val failed = ConcurrentHashMap.newKeySet<Pair<String, String>>()
    private val alternatives = ConcurrentHashMap<String, List<AlternativeSourceHit>>()
    private val activeConfigForSong = ConcurrentHashMap<String, String>()
    private val forced = ConcurrentHashMap<String, String>()

    fun activeConfigIdFor(songPath: String): String? = activeConfigForSong[songPath]
    fun chosenStreamFor(songPath: String): SourceStream? = choices[songPath]?.stream
    fun alternativesFor(songPath: String): List<AlternativeSourceHit> = alternatives[songPath].orEmpty()
    fun forcedConfigFor(songPath: String): String? = forced[songPath]

    fun clearPlayChoice(songPath: String) {
        choices.remove(songPath)
    }

    fun markFailed(songPath: String, configId: String?) {
        choices.remove(songPath)
        if (configId != null && forced[songPath] == configId) {
            forced.remove(songPath)
        }
        if (configId != null) {
            failed += (songPath to configId)
        }
    }

    fun forceSource(song: SongEntity, configId: String, hit: SourceStream? = null) {
        failed.removeIf { it.first == song.path }
        forced[song.path] = configId
        if (hit != null) {
            choices[song.path] = ChosenStream(hit, System.currentTimeMillis(), "forced")
        } else {
            choices.remove(song.path)
        }
    }

    fun clearForce(songPath: String) {
        forced.remove(songPath)
        choices.remove(songPath)
    }

    suspend fun requestForNow(isLosslessOutput: Boolean = true): StreamRequest {
        val cfg = settingsRepository.settings.first()
        val metered = streamResolver.isNetworkMetered()
        var q = if (metered) cfg.sourceQualityMobile else cfg.sourceQualityWifi
        if (q == SourceQuality.Lossless && cfg.losslessOnlyOnLosslessOutputs && !isLosslessOutput) {
            q = SourceQuality.High
        }
        return when (q) {
            SourceQuality.Lossless -> StreamRequest.Lossless
            SourceQuality.High -> StreamRequest.Best
            SourceQuality.Low -> StreamRequest.Capped(128)
        }
    }

    suspend fun findAlternatives(song: SongEntity): List<AlternativeSourceHit> = coroutineScope {
        val req = requestForNow()
        val target = MatchTarget.fromSong(song)
        val own = SourcePath.parse(song.path)
        val active = registry.activeSources()
        val hits = active
            .filterNot { song.isOnline && it.configId == SourceConfig.YOUTUBE_ID }
            .map { src ->
                async {
                    withTimeoutOrNull(SRC_BUDGET_MS) {
                        runCatching { streamFrom(src, song, own, target, req) }.getOrNull()
                    }?.let { stream ->
                        AlternativeSourceHit(configId = src.configId, label = src.displayName, stream = stream)
                    }
                }
            }
            .mapNotNull { it.await() }
        alternatives[song.path] = hits
        hits
    }

    private suspend fun streamFrom(
        src: MusicSource,
        song: SongEntity,
        own: Pair<String, String>?,
        target: MatchTarget,
        req: StreamRequest,
    ): SourceStream? {
        if (own != null && own.first == src.configId) {
            return src.stream(own.second, req)?.copy(configId = src.configId)
        }
        return matchAndStream(src, target, req)
    }

    private suspend fun forcedPlayable(song: SongEntity, allowNetwork: Boolean): PlayableSource? {
        val id = forced[song.path] ?: return null
        if (id == SourceConfig.YOUTUBE_ID && song.isOnline) {
            activeConfigForSong[song.path] = id
            return onlinePlayback.sourceFor(song, allowNetwork = allowNetwork)
        }
        var chosen = choices[song.path]
        val now = System.currentTimeMillis()
        if (chosen == null || chosen.stream.configId != id || now - chosen.atMs >= CHOICE_TTL_MS) {
            if (!allowNetwork) return null
            val src = registry.activeSources().firstOrNull { it.configId == id }
            val req = requestForNow()
            val stream = src?.let {
                streamFrom(it, song, SourcePath.parse(song.path), MatchTarget.fromSong(song), req)
            }
            if (stream == null) {
                forced.remove(song.path)
                return null
            }
            chosen = ChosenStream(stream, now, req.tierKey)
            choices[song.path] = chosen
        }
        activeConfigForSong[song.path] = id
        return toPlayable(chosen.stream)
    }

    private fun toPlayable(stream: SourceStream): PlayableSource = PlayableSource(
        path = stream.url,
        userAgent = stream.userAgent,
        headers = stream.headers,
        streamed = true,
        loudnessDb = stream.loudnessDb,
        codec = stream.format.codec?.uppercase() ?: stream.codec?.uppercase(),
        bitrateKbps = stream.format.kbps ?: stream.bitrateKbps,
        sampleRateHz = stream.format.sampleRateHz,
        bitsPerSample = stream.format.bitDepth,
        channels = stream.format.channels,
    )

    suspend fun forYouTube(
        song: SongEntity,
        allowNetwork: Boolean = true,
        isVideo: Boolean = false,
    ): PlayableSource {
        registry.load()
        if (!isVideo) {
            forcedPlayable(song, allowNetwork)?.let { return it }
        }
        val cfg = settingsRepository.settings.first()
        val req = if (cfg.substituteYoutube && !isVideo && registry.hasBetterAboveYouTube) {
            requestForNow()
        } else {
            null
        }

        if (req != null && req !is StreamRequest.Capped) {
            val now = System.currentTimeMillis()
            val cachedChoice = choices[song.path]
            if (cachedChoice != null &&
                cachedChoice.tierKey == req.tierKey &&
                now - cachedChoice.atMs < CHOICE_TTL_MS &&
                (song.path to (cachedChoice.stream.configId ?: "")) !in failed
            ) {
                activeConfigForSong[song.path] = cachedChoice.stream.configId ?: SourceConfig.YOUTUBE_ID
                maybeCache(song.path, req, cachedChoice.stream)
                return toPlayable(cachedChoice.stream)
            }

            if (cfg.onlinePreferLocal) {
                onlinePlayback.localTwin(song)?.let { twin ->
                    return PlayableSource(
                        path = twin.path,
                        codec = twin.codec,
                        bitrateKbps = twin.bitrateKbps,
                        sampleRateHz = twin.sampleRateHz,
                    )
                }
            }

            sourceCache.cachedPath(song.path, req.tierKey, allowLowerTier = !allowNetwork)?.let { cachedFile ->
                return PlayableSource(path = cachedFile)
            }

            if (allowNetwork) {
                val above = aboveYouTube(song.path)
                if (above.isNotEmpty()) {
                    val pick = bestAcross(
                        sources = above,
                        target = MatchTarget.fromSong(song),
                        request = req,
                        budgetMs = YT_BUDGET_MS,
                        songPathForAlternatives = song.path,
                        graceAfterHitMs = LOSSY_GRACE_MS,
                    )
                    if (pick != null && beatsYouTube(pick.format)) {
                        choices[song.path] = ChosenStream(pick, System.currentTimeMillis(), req.tierKey)
                        activeConfigForSong[song.path] = pick.configId ?: SourceConfig.YOUTUBE_ID
                        maybeCache(song.path, req, pick)
                        return toPlayable(pick)
                    }
                }
            }
        }

        activeConfigForSong[song.path] = SourceConfig.YOUTUBE_ID
        return onlinePlayback.sourceFor(song, allowNetwork = allowNetwork)
    }

    private suspend fun aboveYouTube(songPath: String): List<MusicSource> {
        val active = registry.activeSources()
        val ytIdx = active.indexOfFirst { it.configId == SourceConfig.YOUTUBE_ID }
        val sublist = if (ytIdx == -1) active else active.subList(0, ytIdx)
        return sublist.filter { src ->
            SourceRegistry.canBeatYouTube(src.kind) && (songPath to src.configId) !in failed
        }
    }

    suspend fun downloadStream(song: SongEntity): SourceStream? {
        registry.load()
        if (forced[song.path] == SourceConfig.YOUTUBE_ID) return null
        val chosen = choices[song.path]
        val now = System.currentTimeMillis()
        if (chosen != null &&
            now - chosen.atMs < CHOICE_TTL_MS &&
            chosen.stream.transport == StreamTransport.PROGRESSIVE &&
            (song.path to (chosen.stream.configId ?: "")) !in failed
        ) {
            return chosen.stream
        }
        val cfg = settingsRepository.settings.first()
        if (!cfg.substituteYoutube || !registry.hasBetterAboveYouTube) return null
        val req = requestForNow()
        if (req is StreamRequest.Capped) return null
        val pick = bestAcross(
            sources = aboveYouTube(song.path),
            target = MatchTarget.fromSong(song),
            request = req,
            budgetMs = DOWNLOAD_BUDGET_MS,
        )
        return if (pick != null && pick.transport == StreamTransport.PROGRESSIVE && beatsYouTube(pick.format)) {
            pick
        } else {
            null
        }
    }

    suspend fun warm(song: SongEntity) {
        if (!song.isOnline || forced.containsKey(song.path)) return
        registry.load()
        val cfg = settingsRepository.settings.first()
        if (!cfg.substituteYoutube || !registry.hasBetterAboveYouTube) return
        val req = requestForNow()
        if (req is StreamRequest.Capped) return
        val have = choices[song.path]
        if (have != null && have.tierKey == req.tierKey && System.currentTimeMillis() - have.atMs < CHOICE_TTL_MS) {
            return
        }
        if (sourceCache.cachedPath(song.path, req.tierKey) != null) return
        runCatching {
            val pick = bestAcross(
                sources = aboveYouTube(song.path),
                target = MatchTarget.fromSong(song),
                request = req,
                budgetMs = SRC_BUDGET_MS,
            )
            if (pick != null && beatsYouTube(pick.format)) {
                choices[song.path] = ChosenStream(pick, System.currentTimeMillis(), req.tierKey)
            }
        }
    }

    suspend fun forSource(song: SongEntity, allowNetwork: Boolean = true): PlayableSource {
        registry.load()
        val (parsedConfigId, parsedTrackId) = SourcePath.parse(song.path)
            ?: throw StreamUnavailableException("invalid source path")
        forcedPlayable(song, allowNetwork)?.let { return it }

        val cfg = settingsRepository.settings.first()
        if (cfg.onlinePreferLocal) {
            onlinePlayback.localTwin(song)?.let { twin ->
                return PlayableSource(
                    path = twin.path,
                    codec = twin.codec,
                    bitrateKbps = twin.bitrateKbps,
                    sampleRateHz = twin.sampleRateHz,
                )
            }
        }

        val req = requestForNow()
        sourceCache.cachedPath(song.path, req.tierKey, allowLowerTier = !allowNetwork)?.let { cachedFile ->
            return PlayableSource(path = cachedFile)
        }
        if (!allowNetwork) throw StreamUnavailableException("offline")

        val cachedChoice = choices[song.path]
        if (cachedChoice != null &&
            cachedChoice.tierKey == req.tierKey &&
            System.currentTimeMillis() - cachedChoice.atMs < CHOICE_TTL_MS &&
            (song.path to (cachedChoice.stream.configId ?: "")) !in failed
        ) {
            activeConfigForSong[song.path] = cachedChoice.stream.configId ?: parsedConfigId
            return toPlayable(cachedChoice.stream)
        }

        val active = registry.activeSources()
        val pinned = active.firstOrNull {
            it.configId == parsedConfigId && (song.path to it.configId) !in failed
        }
        val target = MatchTarget.fromSong(song)

        if (req is StreamRequest.Lossless && pinned != null && !pinned.kind.canServeLossless) {
            val pinnedIdx = active.indexOf(pinned)
            val above = active.subList(0, pinnedIdx).filter {
                it.kind.canServeLossless && (song.path to it.configId) !in failed
            }
            for (s in above) {
                val hit = matchAndStream(s, target, req)
                if (hit != null && hit.format.isLossless == true) {
                    choices[song.path] = ChosenStream(hit, System.currentTimeMillis(), req.tierKey)
                    activeConfigForSong[song.path] = s.configId
                    maybeCache(song.path, req, hit)
                    return toPlayable(hit)
                }
            }
        }

        if (pinned != null) {
            val stream = runCatching { pinned.stream(parsedTrackId, req) }.getOrNull()
            if (stream != null) {
                val tagged = stream.copyWithConfig(pinned.configId)
                choices[song.path] = ChosenStream(tagged, System.currentTimeMillis(), req.tierKey)
                activeConfigForSong[song.path] = pinned.configId
                maybeCache(song.path, req, tagged)
                return toPlayable(tagged)
            }
        }

        val others = active.filter {
            it.configId != parsedConfigId && (song.path to it.configId) !in failed
        }
        if (others.isNotEmpty()) {
            val hit = bestAcross(
                sources = others,
                target = target,
                request = req,
                budgetMs = SRC_BUDGET_MS,
                songPathForAlternatives = song.path,
            )
            if (hit != null) {
                choices[song.path] = ChosenStream(hit, System.currentTimeMillis(), req.tierKey)
                activeConfigForSong[song.path] = hit.configId ?: SourceConfig.YOUTUBE_ID
                maybeCache(song.path, req, hit)
                return toPlayable(hit)
            }
        }

        throw StreamUnavailableException("no source has this song")
    }

    private fun maybeCache(songPath: String, req: StreamRequest, stream: SourceStream) {
        // Never double-fetch Monochrome's rate-limited proxy while mpv streams it.
        if (stream.configId == SourceConfig.MONOCHROME_ID) return
        scope.launch {
            val cfg = settingsRepository.settings.first()
            if (!cfg.onlineCachePlayed) return@launch
            delay(15_000L)
            if (activeConfigForSong[songPath] != stream.configId) return@launch
            if ((songPath to (stream.configId ?: "")) in failed) return@launch
            if (!cfg.onlineCachePlayedOnMobile && streamResolver.isNetworkMetered()) return@launch
            val tier = if (req is StreamRequest.Lossless && stream.format.isLossless != true) {
                StreamRequest.Best.tierKey
            } else {
                req.tierKey
            }
            sourceCache.download(songPath, tier, stream)
        }
    }

    suspend fun matchAndStream(
        source: MusicSource,
        target: MatchTarget,
        request: StreamRequest,
    ): SourceStream? {
        val queries = TrackMatcher.queries(target)
        for (q in queries.take(3)) {
            val rows = runCatching {
                source.search(q, limit = 15, request = request, target = target)
            }.getOrNull() ?: return null
            val ranked = TrackMatcher.ranked(rows, target)
            for (row in ranked.take(3)) {
                val stream = runCatching { source.stream(row.trackId, request) }.getOrNull() ?: continue
                if (target.durationMs != null && target.durationMs > 0L) {
                    val streamDurMs = stream.durationSec?.let { it * 1000L } ?: row.durationMs
                    if (streamDurMs > 0L && abs(streamDurMs - target.durationMs) > 3_000L) {
                        continue
                    }
                }
                return stream.copyWithConfig(source.configId)
            }
        }
        return null
    }

    suspend fun bestAcross(
        sources: List<MusicSource>,
        target: MatchTarget,
        request: StreamRequest,
        budgetMs: Long,
        songPathForAlternatives: String? = null,
        graceAfterHitMs: Long? = null,
    ): SourceStream? = coroutineScope {
        if (sources.isEmpty()) return@coroutineScope null
        val hits = ConcurrentHashMap<Int, AlternativeSourceHit>()

        withTimeoutOrNull(budgetMs) {
            val jobs = sources.mapIndexed { idx, src ->
                async {
                    val stream = runCatching { matchAndStream(src, target, request) }.getOrNull()
                    if (stream != null) {
                        hits[idx] = AlternativeSourceHit(src.configId, src.displayName, stream)
                    }
                    idx to stream
                }
            }.toMutableList()

            var graceDeadlineMs: Long? = null
            while (jobs.isNotEmpty()) {
                val now = System.currentTimeMillis()
                val remainingGrace = graceDeadlineMs?.let { (it - now).coerceAtLeast(0L) }
                if (remainingGrace == 0L) break

                val selected = if (remainingGrace != null) {
                    withTimeoutOrNull(remainingGrace) {
                        select<Pair<Int, SourceStream?>> {
                            jobs.forEach { job ->
                                job.onAwait { res ->
                                    jobs.remove(job)
                                    res
                                }
                            }
                        }
                    }
                } else {
                    select<Pair<Int, SourceStream?>> {
                        jobs.forEach { job ->
                            job.onAwait { res ->
                                jobs.remove(job)
                                res
                            }
                        }
                    }
                } ?: break
                val (idx, stream) = selected
                if (idx == -1) break
                if (stream != null) {
                    if (request is StreamRequest.Lossless && stream.format.isLossless == true) {
                        break
                    }
                    if (graceAfterHitMs != null && graceDeadlineMs == null) {
                        graceDeadlineMs = System.currentTimeMillis() + graceAfterHitMs
                    }
                }
            }
            jobs.forEach { it.cancel() }
        }

        if (hits.isEmpty()) return@coroutineScope null
        val orderedHits = sources.indices.mapNotNull { hits[it] }
        if (songPathForAlternatives != null) {
            alternatives[songPathForAlternatives] = orderedHits
        }
        var best: AlternativeSourceHit? = null
        for (h in orderedHits) {
            if (best == null || StreamFormat.isBetter(h.stream.format, best.stream.format)) {
                best = h
            }
        }
        best?.stream
    }

    private fun SourceStream.copyWithConfig(id: String): SourceStream = copy(configId = id)

    companion object {
        private const val CHOICE_TTL_MS = 30L * 60_000L
        private const val YT_BUDGET_MS = 8_000L
        private const val SRC_BUDGET_MS = 10_000L
        private const val DOWNLOAD_BUDGET_MS = 20_000L
        private const val LOSSY_GRACE_MS = 4_000L

        fun beatsYouTube(f: StreamFormat): Boolean =
            f.isLossless == true || (f.kbps ?: 0) > 256
    }
}
