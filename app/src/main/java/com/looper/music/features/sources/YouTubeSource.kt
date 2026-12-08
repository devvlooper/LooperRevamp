package com.looper.music.features.sources

import com.looper.music.BuildConfig
import com.looper.music.data.settings.SettingsRepository
import com.looper.music.features.online.OnlineApi
import com.looper.music.features.online.StreamQuality
import com.looper.music.features.online.StreamResolver
import kotlinx.coroutines.flow.first

/**
 * [MusicSource] adapter wrapping Looper's InnerTube [OnlineApi] & [StreamResolver]
 * while keeping `yt:<videoId>` paths unchanged.
 */
class YouTubeSource(
    override val config: SourceConfig = SourceConfig.youtubeDefault,
    private val onlineApi: OnlineApi,
    private val streamResolver: StreamResolver,
    private val settingsRepository: SettingsRepository,
) : MusicSource {
    override suspend fun health(): SourceHealth {
        val cfg = settingsRepository.settings.first()
        return if (!BuildConfig.ENABLE_ONLINE_STREAMING || !cfg.onlineEnabled) {
            SourceHealth.Unreachable("Online music is turned off")
        } else {
            SourceHealth.Ok("Built in")
        }
    }

    override suspend fun search(query: String, limit: Int): List<SourceTrack> {
        val cfg = settingsRepository.settings.first()
        if (!BuildConfig.ENABLE_ONLINE_STREAMING || !cfg.onlineEnabled) return emptyList()
        val rows = runCatching { onlineApi.searchSongs(query).first }.getOrDefault(emptyList())
        return rows.take(limit).map { s ->
            SourceTrack(
                configId = config.id,
                trackId = s.videoId,
                title = s.title,
                artist = s.artist.orEmpty(),
                album = s.album,
                durationMs = (s.durationMs ?: 0).toLong(),
                artworkUrl = s.thumbnail,
                codec = "OPUS",
            )
        }
    }

    override suspend fun stream(trackId: String, request: StreamRequest): SourceStream? {
        val cfg = settingsRepository.settings.first()
        if (!BuildConfig.ENABLE_ONLINE_STREAMING || !cfg.onlineEnabled) return null
        val q = when (request) {
            is StreamRequest.Lossless, is StreamRequest.Best -> StreamQuality.High
            is StreamRequest.Capped -> if (request.maxKbps <= 128) StreamQuality.Low else StreamQuality.Normal
        }
        val pick = streamResolver.resolve(trackId, quality = q) ?: return null
        val mime = pick.mimeType.lowercase()
        val codec = when {
            mime.contains("opus") -> "opus"
            mime.contains("mp4a") || mime.contains("mp4") || mime.contains("m4a") -> "aac"
            mime.contains("vorbis") -> "vorbis"
            else -> "aac"
        }
        val kbps = pick.bitrateBps.takeIf { it > 0 }?.div(1000)
        return SourceStream(
            url = pick.url,
            codec = codec,
            bitrateKbps = kbps,
            userAgent = pick.userAgent,
            loudnessDb = pick.loudnessDb,
            format = StreamFormat(
                codec = codec,
                kbps = kbps,
                sampleRateHz = pick.sampleRate.takeIf { it > 0 },
                channels = pick.channels.takeIf { it > 0 },
                verified = true,
            ),
        )
    }
}
