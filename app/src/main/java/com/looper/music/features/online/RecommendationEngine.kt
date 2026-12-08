package com.looper.music.features.online

import com.looper.music.core.preferences.AppJsonStore
import com.looper.music.data.db.PlayEventDao
import com.looper.music.data.db.SongDao
import com.looper.music.data.db.SongEntity
import com.looper.music.data.settings.SettingsRepository
import com.looper.music.features.microg.AccountAuth
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.min
import kotlin.random.Random

data class TasteProfile(
    val topArtists: List<String>,
    val topOnlineIds: List<String>,
    val recentSearches: List<String>,
    val genres: List<String>,
    val profiles: List<TasteProfileCluster> = emptyList(),
) {
    val isEmpty: Boolean
        get() = topArtists.isEmpty() &&
            topOnlineIds.isEmpty() &&
            recentSearches.isEmpty() &&
            genres.isEmpty() &&
            profiles.isEmpty()
}

@Serializable
private data class CachedSearchEntry(
    val atMs: Long,
    val songs: List<OnlineSong>,
)

/**
 * Suggestion engine powering [queueContinuation], [forYou], [discover], [buildMixShelves],
 * [rerank], [playlistSuggestions], and [accountQueueSeed] while honoring [NotInterestedStore].
 */
@Singleton
class RecommendationEngine @Inject constructor(
    private val onlineApi: OnlineApi,
    private val tasteProfileStore: TasteProfileStore,
    private val notInterestedStore: NotInterestedStore,
    private val accountAuth: AccountAuth,
    private val accountDataSync: AccountDataSync,
    private val songDao: SongDao,
    private val playEventDao: PlayEventDao,
    private val settingsRepository: SettingsRepository,
    private val jsonStore: AppJsonStore,
) {
    private val searchCacheMutex = Mutex()
    private var searchCache: LinkedHashMap<String, CachedSearchEntry>? = null
    private val inFlightSearches = mutableMapOf<String, CompletableDeferred<List<OnlineSong>>>()

    @Volatile
    var searchMaxAgeMs: Long = 6L * 3_600_000L

    suspend fun buildProfile(force: Boolean = false): TasteProfile {
        val snapshot = tasteProfileStore.getOrBuild(force = force)
        return TasteProfile(
            topArtists = snapshot.topArtists,
            topOnlineIds = snapshot.topOnlineIds,
            recentSearches = snapshot.recentSearches,
            genres = snapshot.genres,
            profiles = snapshot.profiles,
        )
    }

    suspend fun queueContinuation(
        current: SongEntity,
        excludePaths: Set<String>,
        limit: Int = 10,
    ): List<SongEntity> {
        notInterestedStore.load()
        val snapshot = tasteProfileStore.getOrBuild()
        val results = mutableListOf<OnlineSong>()

        fun freshCount(): Int = results.count { s ->
            s.path !in excludePaths && !notInterestedStore.isBlocked(s)
        }

        runCatching {
            var seed = current.videoId
            if (seed == null) {
                val query = "${current.title} ${current.artist.orEmpty()}".trim()
                seed = onlineApi.searchSongs(query, automatic = true).first.firstOrNull()?.videoId
            }
            if (seed != null) {
                results += onlineApi.radio(seed, automatic = true)
                    .filter { it.videoType != VIDEO_TYPE_FAN_UPLOAD }
            }
        }

        if (freshCount() < limit) {
            for (artist in snapshot.topArtists.shuffled().take(2)) {
                runCatching {
                    results += onlineApi.searchSongs("$artist songs", automatic = true).first
                }
                if (freshCount() >= limit) break
            }
        }

        val cfg = settingsRepository.settings.first()
        if (freshCount() < limit && accountAuth.signedIn && cfg.useAccount) {
            val liked = accountDataSync.getAccountFavorites().shuffled()
            results += liked.take(6)
            if (liked.isNotEmpty() && freshCount() < limit) {
                runCatching {
                    results += onlineApi.radio(liked.first().videoId, automatic = true)
                }
            }
        }

        val recentPlays = recentSongPaths(days = 3)
        val ranked = TasteProfileEngine.rankCandidates(
            candidates = results,
            profile = snapshot,
            recentPaths = recentPlays,
            blockedArtists = notInterestedStore.blockedArtists,
            hiddenSongs = notInterestedStore.hiddenSongIds,
            limit = limit * 2,
        )

        val seen = mutableSetOf<String>()
        return ranked
            .filter { it.path !in excludePaths && seen.add(it.videoId) }
            .take(limit)
            .map { it.toSongEntity() }
    }

    suspend fun forYou(profile: TasteProfile): List<OnlineSong> = coroutineScope {
        notInterestedStore.load()
        val snapshot = tasteProfileStore.getOrBuild()
        val forYouTraits = snapshot.traitQueries(max = 2)

        val sources = buildList {
            if (profile.topOnlineIds.isNotEmpty()) {
                add(
                    async {
                        val pickId = profile.topOnlineIds[Random.nextInt(min(3, profile.topOnlineIds.size))]
                        safeSongs { onlineApi.radio(pickId, automatic = true) }
                    },
                )
            }
            for (q in forYouTraits) add(async { songsQuery(q) })
            for (a in profile.topArtists.take(5 - forYouTraits.size)) add(async { songsQuery("$a songs") })
            if (profile.topArtists.isEmpty()) {
                for (g in profile.genres.take(3)) add(async { songsQuery("$g songs") })
            }
            for (q in profile.recentSearches.take(2)) add(async { songsQuery(q) })
        }

        val unranked = interleave(sources.awaitAll(), 60)
        TasteProfileEngine.rankCandidates(
            candidates = unranked,
            profile = snapshot,
            recentPaths = recentSongPaths(days = 3),
            blockedArtists = notInterestedStore.blockedArtists,
            hiddenSongs = notInterestedStore.hiddenSongIds,
            limit = 30,
        )
    }

    suspend fun discover(profile: TasteProfile): List<OnlineSong> = coroutineScope {
        notInterestedStore.load()
        val snapshot = tasteProfileStore.getOrBuild()
        val discoverTraits = snapshot.traitQueries(max = 1)
        val known = songDao.getAllSongs().filter { it.isOnline }.map { it.path }.toSet()

        val sources = buildList {
            for (a in profile.topArtists.take(5 - discoverTraits.size)) {
                add(async { songsQuery("$a latest songs") })
            }
            for (q in discoverTraits) add(async { songsQuery("new $q") })
            for (id in profile.topOnlineIds.drop(1).take(2)) {
                add(async { safeSongs { onlineApi.radio(id, automatic = true) } })
            }
            for (g in profile.genres.take(2)) add(async { songsQuery("new $g songs") })
            if (profile.isEmpty) add(async { songsQuery("new music") })
        }

        val unranked = interleave(sources.awaitAll(), 60).filter { it.path !in known }
        TasteProfileEngine.rankCandidates(
            candidates = unranked,
            profile = snapshot,
            recentPaths = recentSongPaths(days = 3),
            blockedArtists = notInterestedStore.blockedArtists,
            hiddenSongs = notInterestedStore.hiddenSongIds,
            limit = 30,
        )
    }

    suspend fun buildMixShelves(profiles: List<TasteProfileCluster>): List<OnlineShelf> = coroutineScope {
        if (profiles.isEmpty()) return@coroutineScope emptyList()
        notInterestedStore.load()
        val snapshot = tasteProfileStore.getOrBuild()
        val recentPlays = recentSongPaths(days = 3)

        val shelves = mutableListOf<OnlineShelf>()
        for (cluster in profiles) {
            val sources = buildList {
                for (artist in cluster.topArtists.take(2)) add(async { songsQuery("$artist songs") })
                if (cluster.topOnlineSeedIds.isNotEmpty()) {
                    add(async { safeSongs { onlineApi.radio(cluster.topOnlineSeedIds.first(), automatic = true) } })
                }
            }
            val unranked = interleave(sources.awaitAll(), 30)
            val ranked = TasteProfileEngine.rankCandidates(
                candidates = unranked,
                profile = snapshot,
                recentPaths = recentPlays,
                blockedArtists = notInterestedStore.blockedArtists,
                hiddenSongs = notInterestedStore.hiddenSongIds,
                limit = 15,
            )
            if (ranked.isNotEmpty()) {
                shelves += OnlineShelf(title = cluster.displayTitle, songs = ranked)
            }
        }
        shelves
    }

    suspend fun rerank(songs: List<OnlineSong>): List<OnlineSong> {
        if (songs.isEmpty()) return songs
        notInterestedStore.load()
        val snapshot = tasteProfileStore.getOrBuild()
        return TasteProfileEngine.rankCandidates(
            candidates = songs,
            profile = snapshot,
            recentPaths = recentSongPaths(days = 1),
            blockedArtists = notInterestedStore.blockedArtists,
            hiddenSongs = notInterestedStore.hiddenSongIds,
            limit = songs.size,
        )
    }

    suspend fun playlistSuggestions(
        playlistId: String? = null,
        existingSongs: List<OnlineSong> = emptyList(),
        limit: Int = 15,
    ): List<OnlineSong> = coroutineScope {
        notInterestedStore.load()
        val snapshot = tasteProfileStore.getOrBuild()
        val existingIds = existingSongs.map { it.videoId }.toSet()
        val pool = mutableListOf<OnlineSong>()

        val rawPl = if (playlistId != null && playlistId.startsWith("VL")) playlistId.substring(2) else playlistId
        val sources = buildList {
            if (!rawPl.isNullOrEmpty()) {
                add(async { safeSongs { onlineApi.radioPlaylist("RDAMPL$rawPl", automatic = true) } })
            }
            if (existingSongs.isNotEmpty()) {
                for (s in existingSongs.shuffled().take(2)) {
                    add(async { safeSongs { onlineApi.radio(s.videoId, automatic = true) } })
                }
            } else if (snapshot.topOnlineIds.isNotEmpty()) {
                add(async { safeSongs { onlineApi.radio(snapshot.topOnlineIds.first(), automatic = true) } })
            } else {
                for (a in snapshot.topArtists.take(2)) {
                    add(async { songsQuery("$a songs") })
                }
            }
        }

        pool += interleave(sources.awaitAll(), limit * 3)

        val cfg = settingsRepository.settings.first()
        if (accountAuth.signedIn && cfg.useAccount) {
            pool += accountDataSync.getAccountFavorites().shuffled().take(limit)
        }

        val candidates = pool.filter { s ->
            s.videoId !in existingIds &&
                s.videoType != VIDEO_TYPE_FAN_UPLOAD &&
                !notInterestedStore.isBlocked(s)
        }

        val ranked = TasteProfileEngine.rankCandidates(
            candidates = candidates,
            profile = snapshot,
            recentPaths = recentSongPaths(days = 1),
            blockedArtists = notInterestedStore.blockedArtists,
            hiddenSongs = notInterestedStore.hiddenSongIds,
            limit = limit * 2,
        )
        val seen = mutableSetOf<String>()
        ranked.filter { seen.add(it.videoId) }.take(limit)
    }

    suspend fun accountQueueSeed(limit: Int = 25): List<SongEntity> {
        notInterestedStore.load()
        val snapshot = tasteProfileStore.getOrBuild()
        val pool = mutableListOf<OnlineSong>()

        val cfg = settingsRepository.settings.first()
        if (accountAuth.signedIn && cfg.useAccount) {
            val favs = accountDataSync.getAccountFavorites().shuffled()
            pool += favs.take(10)
            if (favs.isNotEmpty()) {
                pool += safeSongs { onlineApi.radio(favs.first().videoId, automatic = true) }
            }
        }

        val profile = TasteProfile(
            topArtists = snapshot.topArtists,
            topOnlineIds = snapshot.topOnlineIds,
            recentSearches = snapshot.recentSearches,
            genres = snapshot.genres,
            profiles = snapshot.profiles,
        )
        if (pool.size < limit) {
            pool += forYou(profile)
        }

        val ranked = TasteProfileEngine.rankCandidates(
            candidates = pool,
            profile = snapshot,
            recentPaths = recentSongPaths(days = 1),
            blockedArtists = notInterestedStore.blockedArtists,
            hiddenSongs = notInterestedStore.hiddenSongIds,
            limit = limit * 2,
        )
        val seen = mutableSetOf<String>()
        return ranked.filter { seen.add(it.videoId) }.take(limit).map { it.toSongEntity() }
    }

    private suspend fun recentSongPaths(days: Int): Set<String> = runCatching {
        val since = System.currentTimeMillis() - days * 24L * 3_600_000L
        playEventDao.getAll().filter { it.playedAt > since }.map { it.songPath }.toSet()
    }.getOrDefault(emptySet())

    private suspend fun songsQuery(q: String): List<OnlineSong> {
        val key = q.trim().lowercase()
        return withTimeoutOrNull(8_000L) {
            cachedSearch(key, q)
        }.orEmpty()
    }

    private suspend fun cachedSearch(key: String, q: String): List<OnlineSong> {
        val deferred: CompletableDeferred<List<OnlineSong>>
        val isOwner: Boolean
        searchCacheMutex.withLock {
            val existing = inFlightSearches[key]
            if (existing != null) {
                deferred = existing
                isOwner = false
            } else {
                val created = CompletableDeferred<List<OnlineSong>>()
                inFlightSearches[key] = created
                deferred = created
                isOwner = true
            }
        }
        if (!isOwner) return deferred.await()

        return try {
            val res = safeSongs {
                val map = searchCacheMutex.withLock {
                    searchCache ?: LinkedHashMap<String, CachedSearchEntry>(SEARCH_CACHE_MAX + 1).also { m ->
                        jsonStore.getJson<Map<String, CachedSearchEntry>>(SEARCH_CACHE_KEY)?.let { saved ->
                            m.putAll(saved)
                        }
                        searchCache = m
                    }
                }
                val now = System.currentTimeMillis()
                val hit = searchCacheMutex.withLock { map[key] }
                if (hit != null && now - hit.atMs < searchMaxAgeMs) {
                    return@safeSongs hit.songs
                }
                val (songs, _) = onlineApi.searchSongs(q, automatic = true)
                searchCacheMutex.withLock {
                    map.remove(key)
                    map[key] = CachedSearchEntry(atMs = now, songs = songs)
                    while (map.size > SEARCH_CACHE_MAX) {
                        val first = map.keys.firstOrNull() ?: break
                        map.remove(first)
                    }
                }
                jsonStore.putJson(SEARCH_CACHE_KEY, map.toMap())
                songs
            }
            deferred.complete(res)
            res
        } finally {
            searchCacheMutex.withLock {
                if (inFlightSearches[key] === deferred) inFlightSearches.remove(key)
            }
        }
    }

    private suspend fun safeSongs(block: suspend () -> List<OnlineSong>): List<OnlineSong> =
        runCatching { block() }.getOrDefault(emptyList())

    private fun interleave(lists: List<List<OnlineSong>>, max: Int): List<OnlineSong> {
        val out = mutableListOf<OnlineSong>()
        val seen = mutableSetOf<String>()
        var i = 0
        while (out.size < max) {
            var any = false
            for (list in lists) {
                if (i < list.size) {
                    any = true
                    if (seen.add(list[i].videoId)) {
                        out += list[i]
                        if (out.size >= max) break
                    }
                }
            }
            if (!any) break
            i++
        }
        return out
    }

    companion object {
        private const val SEARCH_CACHE_KEY = "rec_search_cache_v1"
        private const val SEARCH_CACHE_MAX = 120
    }
}
