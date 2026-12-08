package com.looper.music.ui.components

import android.content.Context
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.view.Surface
import android.view.TextureView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Exponential backoff gate (2s -> 4s -> 8s -> 16s) that resyncs `ytv:` video
 * playback to within ±400ms of the current audio position.
 */
class VideoResyncGate(
    private val toleranceMs: Long = 400L,
    private val minBackoffMs: Long = 2_000L,
    private val maxBackoffMs: Long = 16_000L,
) {
    private var currentBackoffMs: Long = minBackoffMs
    private var lastResyncAtMs: Long = 0L

    fun reset() {
        currentBackoffMs = minBackoffMs
        lastResyncAtMs = 0L
    }

    /**
     * Returns true if a seek was performed to resync video with [audioPositionMs].
     */
    fun checkAndResync(player: ExoPlayer, audioPositionMs: Long, nowMs: Long = System.currentTimeMillis()): Boolean {
        if (audioPositionMs < 0L) return false
        val videoPos = player.currentPosition
        val drift = abs(videoPos - audioPositionMs)
        if (drift <= toleranceMs) {
            currentBackoffMs = minBackoffMs
            return false
        }
        if (nowMs - lastResyncAtMs < currentBackoffMs) return false
        player.seekTo(audioPositionMs)
        lastResyncAtMs = nowMs
        currentBackoffMs = (currentBackoffMs * 2L).coerceAtMost(maxBackoffMs)
        return true
    }
}

/**
 * Reference-counted pool of lightweight looping [ExoPlayer] instances keyed by media URL.
 * Retains idle players for a 10-second grace period so MiniBar <-> NowPlaying <-> Hero
 * transitions hand off seamlessly without re-buffering.
 */
object MotionArtworkPool {
    private const val DISPOSE_GRACE_MS = 10_000L

    private data class Entry(
        val player: ExoPlayer,
        var refCount: Int = 0,
        var disposeJob: Job? = null,
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val entries = LinkedHashMap<String, Entry>()

    fun acquire(context: Context, mediaUrl: String): ExoPlayer {
        val existing = entries[mediaUrl]
        if (existing != null) {
            existing.disposeJob?.cancel()
            existing.disposeJob = null
            existing.refCount += 1
            return existing.player
        }

        val player = ExoPlayer.Builder(context.applicationContext).build().apply {
            repeatMode = Player.REPEAT_MODE_ONE
            volume = 0f
            playWhenReady = true
            setMediaItem(MediaItem.fromUri(mediaUrl))
            prepare()
        }
        entries[mediaUrl] = Entry(player = player, refCount = 1)
        return player
    }

    fun release(mediaUrl: String) {
        val entry = entries[mediaUrl] ?: return
        entry.refCount = (entry.refCount - 1).coerceAtLeast(0)
        if (entry.refCount == 0) {
            entry.disposeJob?.cancel()
            entry.disposeJob = scope.launch {
                delay(DISPOSE_GRACE_MS)
                val current = entries[mediaUrl]
                if (current != null && current.refCount == 0) {
                    entries.remove(mediaUrl)
                    current.player.release()
                }
            }
        }
    }
}

/**
 * Hosts a looping muted [ExoPlayer] rendered onto a [TextureView] with automatic
 * 2.39:1 letterbox zoom-crop and optional [VideoResyncGate] for `ytv:` sources.
 */
@Composable
fun MotionArtworkHost(
    mediaUrl: String,
    modifier: Modifier = Modifier,
    isPlaying: Boolean = true,
    isYoutubeVideo: Boolean = false,
    audioPositionMs: Long = -1L,
    onFirstFrameRendered: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val player = remember(mediaUrl) { MotionArtworkPool.acquire(context, mediaUrl) }
    val resyncGate = remember(mediaUrl) { VideoResyncGate() }

    var videoWidth by remember(mediaUrl) { mutableFloatStateOf(0f) }
    var videoHeight by remember(mediaUrl) { mutableFloatStateOf(0f) }
    var hasRenderedFirstFrame by remember(mediaUrl) { mutableStateOf(false) }

    DisposableEffect(mediaUrl, player) {
        val listener = object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    videoWidth = videoSize.width.toFloat()
                    videoHeight = videoSize.height.toFloat()
                }
            }

            override fun onRenderedFirstFrame() {
                if (!hasRenderedFirstFrame) {
                    hasRenderedFirstFrame = true
                    onFirstFrameRendered?.invoke()
                }
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.clearVideoSurface()
            MotionArtworkPool.release(mediaUrl)
        }
    }

    LaunchedEffect(player, isPlaying) {
        player.playWhenReady = isPlaying
    }

    LaunchedEffect(player, isYoutubeVideo, audioPositionMs, isPlaying) {
        if (isYoutubeVideo && isPlaying && audioPositionMs >= 0L) {
            resyncGate.checkAndResync(player, audioPositionMs)
        }
    }

    Box(modifier = modifier) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                TextureView(ctx).apply {
                    isOpaque = false
                    surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                        private var surface: Surface? = null

                        override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                            surface = Surface(st)
                            player.setVideoSurface(surface)
                            applyCenterCropMatrix(this@apply, w.toFloat(), h.toFloat(), videoWidth, videoHeight)
                        }

                        override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {
                            applyCenterCropMatrix(this@apply, w.toFloat(), h.toFloat(), videoWidth, videoHeight)
                        }

                        override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                            player.clearVideoSurface()
                            surface?.release()
                            surface = null
                            return true
                        }

                        override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit
                    }
                }
            },
            update = { textureView ->
                if (textureView.width > 0 && textureView.height > 0 && videoWidth > 0f && videoHeight > 0f) {
                    applyCenterCropMatrix(
                        textureView,
                        textureView.width.toFloat(),
                        textureView.height.toFloat(),
                        videoWidth,
                        videoHeight,
                    )
                }
            },
        )
    }
}

private fun applyCenterCropMatrix(
    textureView: TextureView,
    viewWidth: Float,
    viewHeight: Float,
    videoWidth: Float,
    videoHeight: Float,
) {
    if (viewWidth <= 0f || viewHeight <= 0f || videoWidth <= 0f || videoHeight <= 0f) return

    val viewRatio = viewWidth / viewHeight
    val videoRatio = videoWidth / videoHeight

    var scaleX = 1f
    var scaleY = 1f
    if (videoRatio > viewRatio) {
        scaleX = videoRatio / viewRatio
    } else {
        scaleY = viewRatio / videoRatio
    }

    // Automatic 2.39:1 letterbox zoom crop for cinemascope / wide music videos
    if (videoRatio >= 2.0f) {
        val letterboxZoom = (videoRatio / 1.7778f).coerceIn(1.0f, 1.45f)
        scaleX *= letterboxZoom
        scaleY *= letterboxZoom
    }

    val matrix = Matrix().apply {
        setScale(scaleX, scaleY, viewWidth / 2f, viewHeight / 2f)
    }
    textureView.setTransform(matrix)
}
