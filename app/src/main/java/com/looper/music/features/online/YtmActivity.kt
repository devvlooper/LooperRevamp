package com.looper.music.features.online

import com.looper.music.data.settings.SettingsRepository
import com.looper.music.features.microg.AccountAuth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Mirrors user activity and library edits to the signed-in YouTube Music account
 * via [SyncQueue] (offline-safe) or direct InnerTube calls.
 * Nothing is sent when signed out or when `useAccount` is off.
 */
@Singleton
class YtmActivity @Inject constructor(
    private val innerTube: InnerTubeClient,
    private val onlineApi: OnlineApi,
    private val accountAuth: AccountAuth,
    private val accountDataSync: AccountDataSync,
    private val syncQueue: SyncQueue,
    private val settingsRepository: SettingsRepository,
    private val http: OkHttpClient,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    init {
        syncQueue.executor = ::executeQueued
    }

    fun rawPlaylistId(id: String): String =
        if (id.startsWith("VL")) id.substring(2) else id

    private fun accountKey(): String {
        val s = accountAuth.currentSession
        return s?.microgAccount ?: s?.displayName ?: "default"
    }

    private suspend fun hasAuth(): Boolean = accountAuth.headers().isNotEmpty()

    suspend fun like(videoId: String, liked: Boolean, song: OnlineSong? = null) {
        if (!hasAuth()) return
        scope.launch { accountDataSync.noteFavorite(videoId, liked, song = song) }
        syncQueue.enqueue(
            kind = if (liked) SyncWriteKind.LIKE else SyncWriteKind.REMOVELIKE,
            args = mapOf("videoId" to JsonPrimitive(videoId)),
            accountKey = accountKey(),
        )
    }

    suspend fun dislike(videoId: String, disliked: Boolean) {
        val cfg = settingsRepository.settings.first()
        if (!cfg.sendDislikesToYouTube || !hasAuth()) return
        if (disliked) {
            scope.launch { accountDataSync.noteFavorite(videoId, liked = false) }
        }
        syncQueue.enqueue(
            kind = if (disliked) SyncWriteKind.DISLIKE else SyncWriteKind.REMOVELIKE,
            args = mapOf("videoId" to JsonPrimitive(videoId)),
            accountKey = accountKey(),
        )
    }

    /** Reports an online play to YouTube Music watch history (`playbackTracking.videostatsPlaybackUrl`). */
    suspend fun report(videoId: String) {
        val cfg = settingsRepository.settings.first()
        if (!cfg.sendHistoryToYouTube || cfg.isPrivateSessionActive || !hasAuth()) return
        syncQueue.enqueue(
            kind = SyncWriteKind.HISTORY,
            args = mapOf("videoId" to JsonPrimitive(videoId)),
            accountKey = accountKey(),
        )
    }

    suspend fun subscribe(
        channelId: String,
        subscribed: Boolean,
        artist: OnlineCollection? = null,
    ) {
        if (channelId.isEmpty() || !hasAuth()) return
        if (artist != null) {
            scope.launch { accountDataSync.noteArtistSubscription(artist, subscribed) }
        }
        syncQueue.enqueue(
            kind = if (subscribed) SyncWriteKind.SUBSCRIBE else SyncWriteKind.UNSUBSCRIBE,
            args = mapOf("channelId" to JsonPrimitive(channelId)),
            accountKey = accountKey(),
        )
    }

    suspend fun savePlaylistOrAlbum(
        playlistId: String,
        saved: Boolean,
        collection: OnlineCollection? = null,
    ) {
        val raw = rawPlaylistId(playlistId)
        if (raw.isEmpty() || !hasAuth()) return
        if (collection != null) {
            scope.launch {
                if (collection.kind == CollectionKind.ALBUM) {
                    accountDataSync.noteAlbumSaved(collection, saved)
                } else {
                    accountDataSync.notePlaylistSaved(collection, saved)
                }
            }
        }
        syncQueue.enqueue(
            kind = if (saved) SyncWriteKind.SAVE_PLAYLIST else SyncWriteKind.UNSAVE_PLAYLIST,
            args = mapOf("playlistId" to JsonPrimitive(raw)),
            accountKey = accountKey(),
        )
    }

    suspend fun createPlaylist(
        title: String,
        privacyStatus: String = "PRIVATE",
        videoIds: List<String> = emptyList(),
    ): String? {
        if (!hasAuth()) return null
        val cleanIds = videoIds.filter { it.isNotEmpty() }
        return runCatching {
            val body = buildMap<String, Any?> {
                put("title", title.trim())
                put("privacyStatus", privacyStatus)
                if (cleanIds.isNotEmpty()) put("videoIds", cleanIds)
            }
            val res = innerTube.music("playlist/create", body)
            val createdId = (res["playlistId"] as? JsonPrimitive)?.contentOrNull
                ?: OnlineParsers.findAll(res, "browseEndpoint").firstOrNull()
                    ?.get("browseId")?.let { (it as? JsonPrimitive)?.contentOrNull }
                ?: return null
            if (createdId.isEmpty()) return null
            val raw = rawPlaylistId(createdId)
            val browseId = "VL$raw"
            accountDataSync.notePlaylistCreated(
                OnlineCollection(
                    browseId = browseId,
                    title = title.trim(),
                    kind = CollectionKind.PLAYLIST,
                    subtitle = "${cleanIds.size} songs",
                    isOwned = true,
                    playlistId = raw,
                ),
            )
            browseId
        }.getOrNull()
    }

    suspend fun addToPlaylist(playlistId: String, videoIds: List<String>): Boolean {
        val raw = rawPlaylistId(playlistId)
        val ids = videoIds.filter { it.isNotEmpty() }.distinct()
        if (raw.isEmpty() || ids.isEmpty() || !hasAuth()) return false
        return try {
            innerTube.music(
                "browse/edit_playlist",
                mapOf(
                    "playlistId" to raw,
                    "actions" to ids.map { id ->
                        mapOf("action" to "ACTION_ADD_VIDEO", "addedVideoId" to id)
                    },
                ),
            )
            true
        } catch (e: InnerTubeException) {
            if (e.status == 400 || e.status == 403 || e.status == 404) return false
            syncQueue.enqueue(
                kind = SyncWriteKind.PLAYLIST_ADD,
                args = mapOf(
                    "playlistId" to JsonPrimitive(raw),
                    "videoIds" to JsonArray(ids.map { JsonPrimitive(it) }),
                ),
                accountKey = accountKey(),
            )
            true
        } catch (_: Throwable) {
            syncQueue.enqueue(
                kind = SyncWriteKind.PLAYLIST_ADD,
                args = mapOf(
                    "playlistId" to JsonPrimitive(raw),
                    "videoIds" to JsonArray(ids.map { JsonPrimitive(it) }),
                ),
                accountKey = accountKey(),
            )
            true
        }
    }

    suspend fun removeFromPlaylist(
        playlistId: String,
        videoId: String,
        setVideoId: String? = null,
    ): Boolean {
        val raw = rawPlaylistId(playlistId)
        if (raw.isEmpty() || videoId.isEmpty() || !hasAuth()) return false

        var resolvedSetId = setVideoId?.takeIf { it.isNotEmpty() }
        if (resolvedSetId == null) {
            resolvedSetId = runCatching {
                onlineApi.page("VL$raw").songs
                    .firstOrNull { it.videoId == videoId && !it.setVideoId.isNullOrEmpty() }
                    ?.setVideoId
            }.getOrNull()
        }
        if (resolvedSetId.isNullOrEmpty()) return false

        return try {
            innerTube.music(
                "browse/edit_playlist",
                mapOf(
                    "playlistId" to raw,
                    "actions" to listOf(
                        mapOf(
                            "action" to "ACTION_REMOVE_VIDEO",
                            "removedVideoId" to videoId,
                            "setVideoId" to resolvedSetId,
                        ),
                    ),
                ),
            )
            true
        } catch (e: InnerTubeException) {
            if (e.status == 400 || e.status == 403 || e.status == 404) return false
            syncQueue.enqueue(
                kind = SyncWriteKind.PLAYLIST_REMOVE,
                args = mapOf(
                    "playlistId" to JsonPrimitive(raw),
                    "videoId" to JsonPrimitive(videoId),
                    "setVideoId" to JsonPrimitive(resolvedSetId),
                ),
                accountKey = accountKey(),
            )
            true
        } catch (_: Throwable) {
            syncQueue.enqueue(
                kind = SyncWriteKind.PLAYLIST_REMOVE,
                args = mapOf(
                    "playlistId" to JsonPrimitive(raw),
                    "videoId" to JsonPrimitive(videoId),
                    "setVideoId" to JsonPrimitive(resolvedSetId),
                ),
                accountKey = accountKey(),
            )
            true
        }
    }

    suspend fun renamePlaylist(playlistId: String, newTitle: String): Boolean {
        val raw = rawPlaylistId(playlistId)
        val title = newTitle.trim()
        if (raw.isEmpty() || title.isEmpty() || !hasAuth()) return false
        return runCatching {
            innerTube.music(
                "browse/edit_playlist",
                mapOf(
                    "playlistId" to raw,
                    "actions" to listOf(
                        mapOf("action" to "ACTION_SET_PLAYLIST_NAME", "playlistName" to title),
                    ),
                ),
            )
            accountDataSync.notePlaylistRenamed(raw, title)
            true
        }.getOrDefault(false)
    }

    suspend fun deletePlaylist(playlistId: String): Boolean {
        val raw = rawPlaylistId(playlistId)
        if (raw.isEmpty() || !hasAuth()) return false
        return runCatching {
            innerTube.music("playlist/delete", mapOf("playlistId" to raw))
            accountDataSync.notePlaylistRemoved(raw)
            true
        }.getOrDefault(false)
    }

    suspend fun sendFeedback(feedbackToken: String, removedHistoryVideoId: String? = null) {
        if (feedbackToken.isEmpty() || !hasAuth()) return
        if (removedHistoryVideoId != null) {
            scope.launch { accountDataSync.removeHistoryItem(removedHistoryVideoId) }
        }
        syncQueue.enqueue(
            kind = SyncWriteKind.FEEDBACK,
            args = mapOf("feedbackToken" to JsonPrimitive(feedbackToken)),
            accountKey = accountKey(),
        )
    }

    private suspend fun executeQueued(w: PendingWrite) {
        val auth = accountAuth.headers()
        if (auth.isEmpty()) throw InnerTubeException("Not signed in", status = 401)
        when (w.kind) {
            SyncWriteKind.LIKE -> innerTube.music("like/like", mapOf("target" to mapOf("videoId" to w.str("videoId"))))
            SyncWriteKind.DISLIKE -> innerTube.music("like/dislike", mapOf("target" to mapOf("videoId" to w.str("videoId"))))
            SyncWriteKind.REMOVELIKE -> innerTube.music("like/removelike", mapOf("target" to mapOf("videoId" to w.str("videoId"))))
            SyncWriteKind.SUBSCRIBE -> innerTube.music("subscription/subscribe", mapOf("channelIds" to listOf(w.str("channelId"))))
            SyncWriteKind.UNSUBSCRIBE -> innerTube.music("subscription/unsubscribe", mapOf("channelIds" to listOf(w.str("channelId"))))
            SyncWriteKind.SAVE_PLAYLIST -> innerTube.music("like/like", mapOf("target" to mapOf("playlistId" to w.str("playlistId"))))
            SyncWriteKind.UNSAVE_PLAYLIST -> innerTube.music("like/removelike", mapOf("target" to mapOf("playlistId" to w.str("playlistId"))))
            SyncWriteKind.PLAYLIST_ADD -> {
                val ids = (w.args["videoIds"]?.jsonArray).orEmpty().mapNotNull { it.jsonPrimitive.contentOrNull }
                innerTube.music(
                    "browse/edit_playlist",
                    mapOf(
                        "playlistId" to w.str("playlistId"),
                        "actions" to ids.map { id ->
                            mapOf("action" to "ACTION_ADD_VIDEO", "addedVideoId" to id)
                        },
                    ),
                )
            }
            SyncWriteKind.PLAYLIST_REMOVE -> innerTube.music(
                "browse/edit_playlist",
                mapOf(
                    "playlistId" to w.str("playlistId"),
                    "actions" to listOf(
                        mapOf(
                            "action" to "ACTION_REMOVE_VIDEO",
                            "removedVideoId" to w.str("videoId"),
                            "setVideoId" to w.str("setVideoId"),
                        ),
                    ),
                ),
            )
            SyncWriteKind.FEEDBACK -> innerTube.music(
                "feedback",
                mapOf("feedbackTokens" to listOf(w.str("feedbackToken"))),
            )
            SyncWriteKind.HISTORY -> {
                val videoId = w.str("videoId") ?: return
                sendHistoryPing(videoId, auth)
            }
        }
    }

    private suspend fun sendHistoryPing(videoId: String, auth: Map<String, String>) {
        val body = innerTube.music("player", mapOf("videoId" to videoId), automatic = true)
        val tracking = body["playbackTracking"] as? JsonObject ?: return
        val baseUrl = (tracking["videostatsPlaybackUrl"] as? JsonObject)
            ?.get("baseUrl")?.jsonPrimitive?.contentOrNull ?: return
        val parsed = baseUrl.toHttpUrlOrNull() ?: return
        val finalUrl = parsed.newBuilder()
            .setQueryParameter("ver", "2")
            .setQueryParameter("c", "WEB_REMIX")
            .setQueryParameter("cpn", innerTube.randomNonce(16))
            .build()
        withContext(Dispatchers.IO) {
            val req = Request.Builder()
                .url(finalUrl)
                .header("User-Agent", InnerTubeClients.BROWSER_UA)
                .apply {
                    for ((k, v) in auth) header(k, v)
                }
                .build()
            http.newCall(req).execute().close()
        }
    }
}
