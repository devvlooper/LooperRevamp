package com.looper.music.ui.welcome

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.looper.music.R
import com.looper.music.core.preferences.AppJsonStore
import com.looper.music.core.theme.AppColors
import com.looper.music.core.theme.AppCurves
import com.looper.music.core.theme.AppDurations
import com.looper.music.core.theme.AppRadius
import com.looper.music.core.theme.AppSpacing
import com.looper.music.core.theme.rememberReducedMotion
import com.looper.music.data.db.SongDao
import com.looper.music.data.scanner.StorageAccess
import com.looper.music.features.online.CollectionKind
import com.looper.music.features.online.OnlineApi
import com.looper.music.features.online.OnlineCollection
import com.looper.music.platform.TouchHaptics
import com.looper.music.ui.components.OptimizedImage
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class TasteArtist(
    val n: String,
    val b: String? = null,
    val t: String? = null,
)

@Serializable
data class OnlineTasteProfile(
    val artists: List<TasteArtist> = emptyList(),
    val genres: List<String> = emptyList(),
    val seen: Boolean = false,
) {
    fun hasArtist(name: String): Boolean =
        artists.any { it.n.equals(name, ignoreCase = true) }
}

private val tasteJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
}

/**
 * Fixed genre list: YouTube Music's own genre grid is per country and
 * mostly languages and regions, so it does not work as a taste list.
 * Provides over 70 familiar genres, moods, and styles.
 */
private val kBaseGenres = listOf(
    "Pop", "Hip-hop", "Rock", "Electronic", "R&B", "Indie", "Jazz",
    "Classical", "Metal", "Country", "Latin", "K-pop", "Bollywood", "Punjabi",
    "Lo-fi", "Reggae", "Blues", "Folk", "Soul", "Afrobeats", "EDM", "Devotional",
    "Acoustic", "Ambient", "Funk", "House", "Techno", "Punk", "Disco",
    "Synthwave", "Soundtracks", "Sufi",
    // Expanded 35+ familiar genres, moods, and styles
    "Dance", "Alternative", "Hard Rock", "Classic Rock", "Indie Rock", "Indie Pop",
    "Trap", "Old School Hip-Hop", "Drill", "Deep House", "Dubstep", "Drum & Bass",
    "Trance", "Heavy Metal", "Nu-Metal", "Acoustic Pop", "Chill & Relax",
    "Workout", "Focus & Study", "Sleep", "Party", "80s Retro", "90s Hits",
    "2000s Nostalgia", "Ghazals", "Bhangra", "Telugu", "Tamil", "Kannada",
    "Malayalam", "Reggaeton", "Bachata", "Salsa", "Anime & J-Rock", "J-Pop",
    "C-Pop", "Gospel", "Piano & Instrumental", "Chillhop", "Post-Punk", "Grunge",
    "Progressive Rock", "Ska",
)

/**
 * Sub-genres or similar genres to expand dynamically when a genre is picked.
 */
private val kSimilarGenres: Map<String, List<String>> = mapOf(
    "Rock" to listOf("Hard Rock", "Alternative Rock", "Classic Rock", "Indie Rock", "Grunge", "Progressive Rock"),
    "Hip-hop" to listOf("Trap", "Old School Hip-Hop", "Drill", "Boom Bap", "Conscious Rap"),
    "Pop" to listOf("Dance Pop", "Synthpop", "Indie Pop", "Electropop", "Teen Pop"),
    "Electronic" to listOf("House", "Techno", "Dubstep", "Drum & Bass", "Trance", "Deep House"),
    "EDM" to listOf("Progressive House", "Future Bass", "Electro House", "Hardstyle"),
    "Metal" to listOf("Heavy Metal", "Nu-Metal", "Death Metal", "Thrash Metal", "Power Metal"),
    "R&B" to listOf("Contemporary R&B", "Neo-Soul", "Quiet Storm", "Alternative R&B"),
    "Jazz" to listOf("Smooth Jazz", "Bebop", "Fusion", "Vocal Jazz", "Bossa Nova"),
    "Classical" to listOf("Baroque", "Romantic", "Orchestral", "Contemporary Classical"),
    "Country" to listOf("Contemporary Country", "Bluegrass", "Country Pop", "Americana"),
    "Latin" to listOf("Reggaeton", "Bachata", "Salsa", "Latin Pop", "Cumbia"),
    "K-pop" to listOf("K-R&B", "K-Hip Hop", "K-Indie", "K-Rock"),
    "Bollywood" to listOf("Bollywood Romantic", "Bollywood Dance", "Retro Bollywood", "Sufi Bollywood", "Ghazals"),
    "Punjabi" to listOf("Punjabi Pop", "Bhangra", "Punjabi Hip-hop", "Punjabi Folk"),
    "Indie" to listOf("Indie Folk", "Dream Pop", "Shoegaze", "Post-Punk"),
    "Lo-fi" to listOf("Lo-fi Beats", "Chillhop", "Study Beats", "Sleep Lo-fi"),
    "Reggae" to listOf("Roots Reggae", "Dub", "Dancehall", "Ska"),
    "Blues" to listOf("Delta Blues", "Chicago Blues", "Blues Rock", "Electric Blues"),
    "Folk" to listOf("Contemporary Folk", "Traditional Folk", "Folk Rock", "Acoustic Folk"),
    "Soul" to listOf("Southern Soul", "Motown", "Northern Soul", "Neo-Soul"),
    "Afrobeats" to listOf("Amapiano", "Afro-pop", "Highlife"),
    "House" to listOf("Deep House", "Tech House", "Progressive House"),
    "Techno" to listOf("Melodic Techno", "Industrial Techno", "Peak Time Techno"),
    "Punk" to listOf("Pop Punk", "Hardcore Punk", "Post-Punk"),
    "Disco" to listOf("Nu-Disco", "Italo Disco", "Euro Disco"),
    "Synthwave" to listOf("Retrowave", "Darksynth", "Chillwave"),
    "Devotional" to listOf("Bhajans", "Kirtan", "Gospel", "Chants"),
    "Sufi" to listOf("Qawwali", "Sufi Rock", "Mystic Sufi"),
    "Soundtracks" to listOf("Film Scores", "Video Game Music", "Anime OST"),
    "Ambient" to listOf("Dark Ambient", "Drone", "Space Ambient"),
    "Acoustic" to listOf("Acoustic Pop", "Acoustic Rock", "Fingerstyle Guitar"),
    "Funk" to listOf("P-Funk", "Funk Rock", "Boogie"),
    "Dance" to listOf("Dance Pop", "Club Dance", "Eurodance", "Electro Pop", "Nu-Disco"),
    "Alternative" to listOf("Alternative Rock", "Indie Alternative", "Grunge", "Post-Grunge", "Emo"),
    "Alternative Rock" to listOf("Post-Grunge", "Britpop", "Shoegaze", "Modern Rock"),
    "Hard Rock" to listOf("Arena Rock", "Glam Metal", "Blues Rock", "Stoner Rock"),
    "Classic Rock" to listOf("Psychedelic Rock", "Southern Rock", "Heartland Rock", "Folk Rock"),
    "Indie Rock" to listOf("Garage Rock", "Post-Punk Revival", "Math Rock", "Indie Pop"),
    "Indie Pop" to listOf("Chamber Pop", "Twee Pop", "Dream Pop", "Bedroom Pop"),
    "Trap" to listOf("Southern Trap", "Melodic Trap", "Cloud Rap", "Latin Trap"),
    "Old School Hip-Hop" to listOf("Golden Age Hip Hop", "East Coast Hip Hop", "West Coast Rap", "G-Funk"),
    "Drill" to listOf("UK Drill", "Chicago Drill", "Brooklyn Drill"),
    "Deep House" to listOf("Melodic Deep House", "Soulful House", "Vocal Deep House"),
    "Dubstep" to listOf("Brostep", "Melodic Dubstep", "Riddim", "Tearout"),
    "Drum & Bass" to listOf("Liquid DnB", "Jump Up", "Neurofunk", "Jungle"),
    "Trance" to listOf("Uplifting Trance", "Psytrance", "Progressive Trance", "Vocal Trance"),
    "Heavy Metal" to listOf("Speed Metal", "Groove Metal", "Doom Metal", "Power Metal"),
    "Nu-Metal" to listOf("Rap Metal", "Alternative Metal", "Industrial Metal"),
    "Acoustic Pop" to listOf("Singer-Songwriter", "Folk Pop", "Unplugged", "Coffeehouse"),
    "Chill & Relax" to listOf("Chillout", "Downtempo", "Ambient Chill", "Lounge"),
    "Workout" to listOf("Cardio Pop", "Workout EDM", "Gym Hip Hop", "High Energy"),
    "Focus & Study" to listOf("Brain Food", "Study Lo-fi", "Classical Focus", "Deep Concentration"),
    "Sleep" to listOf("Sleep Ambient", "White Noise", "Peaceful Piano", "Nature Sounds"),
    "Party" to listOf("Club Bangers", "Party Anthems", "Festival Hits", "Mashups"),
    "80s Retro" to listOf("80s Synthpop", "80s New Wave", "80s Hair Metal", "80s Pop Hits"),
    "90s Hits" to listOf("90s Dance", "90s R&B", "90s Alt Rock", "90s Pop"),
    "2000s Nostalgia" to listOf("2000s Pop", "2000s Hip Hop", "2000s Emo", "2000s R&B"),
    "Ghazals" to listOf("Classic Ghazal", "Modern Ghazal", "Sufi Ghazal"),
    "Bhangra" to listOf("Modern Bhangra", "Desi Hip Hop", "Folk Bhangra"),
    "Telugu" to listOf("Tollywood Hits", "Telugu Melody", "Telugu Folk", "Telugu Mass Beats"),
    "Tamil" to listOf("Kollywood Hits", "Tamil Melody", "Tamil Kuthu", "Tamil Indie"),
    "Kannada" to listOf("Chandanavana Hits", "Kannada Melody", "Kannada Folk"),
    "Malayalam" to listOf("Mollywood Hits", "Malayalam Melody", "Malayalam Indie"),
    "Reggaeton" to listOf("Old School Reggaeton", "Perreo", "Urbano Latino"),
    "Bachata" to listOf("Bachata Sensual", "Traditional Bachata", "Urban Bachata"),
    "Salsa" to listOf("Salsa Dura", "Salsa Romantica", "Timba"),
    "Anime & J-Rock" to listOf("Anime Openings", "J-Rock Hits", "Vocaloid", "Japanese City Pop"),
    "J-Pop" to listOf("City Pop", "J-Pop Idol", "Shibuya-kei", "J-Dance"),
    "C-Pop" to listOf("Mandopop", "Cantopop", "Chinese Hip Hop"),
    "Gospel" to listOf("Contemporary Gospel", "Urban Gospel", "Praise & Worship"),
    "Piano & Instrumental" to listOf("Solo Piano", "Cinematic Strings", "Neo-Classical", "Film Scores"),
    "Chillhop" to listOf("Jazzhop", "Chill Beats", "Instrumental Hip Hop"),
    "Post-Punk" to listOf("Gothic Rock", "Darkwave", "Coldwave", "No Wave"),
    "Grunge" to listOf("Seattle Sound", "Riot Grrrl", "Sludge Rock"),
    "Progressive Rock" to listOf("Art Rock", "Symphonic Rock", "Space Rock", "Krautrock"),
    "Ska" to listOf("2 Tone", "Ska Punk", "Third Wave Ska"),
)

/**
 * Universal pool of familiar household-name artists to ensure initial list
 * is instantly recognizable and easy to pick from.
 */
private val kFamiliarArtistSeeds = listOf(
    "Taylor Swift", "The Weeknd", "Drake", "Eminem", "Billie Eilish",
    "Ed Sheeran", "Ariana Grande", "Coldplay", "Bruno Mars", "Dua Lipa",
    "Justin Bieber", "Post Malone", "Kendrick Lamar", "Imagine Dragons", "Queen",
    "BTS", "Bad Bunny", "Arijit Singh", "Diljit Dosanjh", "Shreya Ghoshal",
    "AP Dhillon", "Sidhu Moose Wala", "Pritam", "A.R. Rahman", "Karan Aujla",
    "Anirudh Ravichander", "Lana Del Rey", "Arctic Monkeys", "Linkin Park", "Nirvana",
    "David Guetta", "Calvin Harris", "Avicii", "Alan Walker", "Travis Scott",
    "Olivia Rodrigo", "Harry Styles", "SZA", "Katy Perry", "Lady Gaga",
    "Shakira", "Maroon 5", "Adele", "Beyoncé", "Rihanna",
    "Michael Jackson", "Charlie Puth", "Shawn Mendes", "Daft Punk", "Twenty One Pilots",
    "Marshmello", "Martin Garrix", "Kygo", "Kanye West",
)

private val kGenreSplitRegex = Regex("[;/,|]")

/**
 * First-run interest profile: genres, then artists. Every pick is saved as
 * it is made (`AppJsonStore("online_taste")`), so leaving half-way keeps it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TasteSetupScreen(
    jsonStore: AppJsonStore? = null,
    onBack: (() -> Unit)? = null,
    onDone: (() -> Unit)? = null,
    steps: Pair<String, String>? = null,
    startOnArtists: Boolean = false,
    songDao: SongDao? = null,
    onlineApi: OnlineApi? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val reducedMotion = rememberReducedMotion()

    val entryPoint = remember(context.applicationContext) {
        runCatching {
            EntryPointAccessors.fromApplication(
                context.applicationContext,
                WelcomeEntryPoint::class.java,
            )
        }.getOrNull()
    }
    val resolvedJsonStore = jsonStore ?: entryPoint?.jsonStore()
    val resolvedSongDao = songDao ?: entryPoint?.songDao()
    val resolvedOnlineApi = onlineApi ?: entryPoint?.onlineApi()

    var substep by remember(startOnArtists) { mutableIntStateOf(if (startOnArtists) 1 else 0) }
    var reverseSubstep by remember { mutableStateOf(false) }
    var genreQuery by remember { mutableStateOf("") }
    var artistQuery by remember { mutableStateOf("") }

    var taste by remember { mutableStateOf(OnlineTasteProfile()) }
    var localGenres by remember { mutableStateOf<List<String>>(emptyList()) }
    val expandedGenres = remember { mutableStateListOf<String>() }

    var artists by remember { mutableStateOf<List<OnlineCollection>>(emptyList()) }
    var loadingArtists by remember { mutableStateOf(false) }
    val expandedArtists = remember { mutableSetOf<String>() }
    val freshArtists = remember { mutableSetOf<String>() }
    var searchDebounceJob by remember { mutableStateOf<Job?>(null) }

    suspend fun persistTaste(updated: OnlineTasteProfile, clearArtistsForYou: Boolean = false) {
        taste = updated
        val store = resolvedJsonStore ?: return
        store.putString(AppJsonStore.Keys.ONLINE_TASTE, tasteJson.encodeToString(updated))
        store.putJson("taste_genres", updated.genres)
        store.putJson("taste_artists", updated.artists.map { it.n })
        if (clearArtistsForYou) {
            store.remove(AppJsonStore.Keys.ONLINE_ARTISTS_FOR_YOU)
        }
    }

    suspend fun toggleGenre(g: String) {
        val nextGenres = if (g in taste.genres) {
            taste.genres.filter { it != g }
        } else {
            taste.genres + g
        }
        persistTaste(taste.copy(genres = nextGenres))
    }

    suspend fun toggleArtist(artist: TasteArtist) {
        val willFollow = !taste.hasArtist(artist.n)
        val nextArtists = if (willFollow) {
            listOf(artist) + taste.artists.filterNot { it.n.equals(artist.n, ignoreCase = true) }
        } else {
            taste.artists.filterNot { it.n.equals(artist.n, ignoreCase = true) }
        }
        persistTaste(taste.copy(artists = nextArtists), clearArtistsForYou = true)
    }

    fun addArtists(xs: List<OnlineCollection>, front: Boolean = false) {
        if (xs.isEmpty()) return
        val have = artists.mapTo(mutableSetOf()) { it.title.lowercase() }
        val fresh = xs.filter { have.add(it.title.lowercase()) }
        if (fresh.isEmpty()) return
        artists = if (front) fresh + artists else artists + fresh
    }

    suspend fun searchArtists(q: String): List<OnlineCollection> {
        val api = resolvedOnlineApi ?: return emptyList()
        return runCatching {
            api.searchCollections(q, CollectionKind.ARTIST)
        }.getOrDefault(emptyList())
    }

    suspend fun resolveArtist(name: String, loose: Boolean = false): OnlineCollection? {
        val results = searchArtists(name)
        return results.firstOrNull { it.title.equals(name, ignoreCase = true) }
            ?: if (loose) results.firstOrNull() else null
    }

    suspend fun loadArtists() {
        if (loadingArtists || artists.isNotEmpty()) return
        loadingArtists = true
        try {
            if (resolvedOnlineApi != null) {
                coroutineScope {
                    val mineJob = async {
                        val localNames = topLocalSingleValues(resolvedSongDao, 8) { it.artist }
                        val found = localNames.map { async { resolveArtist(it) } }.awaitAll().filterNotNull()
                        addArtists(found, front = true)
                        if (taste.artists.isEmpty()) {
                            for (c in found) {
                                toggleArtist(TasteArtist(n = c.title, b = c.browseId, t = c.thumbnail))
                            }
                        }
                    }
                    val familiarJob = async {
                        kFamiliarArtistSeeds.take(24).map { name ->
                            async {
                                val c = resolveArtist(name, loose = true)
                                if (c != null) addArtists(listOf(c))
                            }
                        }.awaitAll()
                    }
                    val popularJob = async {
                        listOf(
                            "top global artists",
                            "billboard hot 100 artists",
                            "popular artists hits",
                            "trending music artists",
                        ).map { q ->
                            async { addArtists(searchArtists(q)) }
                        }.awaitAll()
                    }
                    awaitAll(mineJob, familiarJob, popularJob)
                }
            }
            if (artists.isEmpty()) {
                addArtists(
                    kFamiliarArtistSeeds.map { name ->
                        OnlineCollection(
                            browseId = "",
                            title = name,
                            kind = CollectionKind.ARTIST,
                            thumbnail = null,
                        )
                    },
                )
            }
        } finally {
            loadingArtists = false
        }
    }

    suspend fun loadGenreArtists() {
        val genres = taste.genres.take(8)
        if (genres.isEmpty() || resolvedOnlineApi == null) return
        coroutineScope {
            genres.map { g ->
                async { addArtists(searchArtists("$g top artists")) }
            }.awaitAll()
        }
    }

    suspend fun expandSimilarArtists(artist: OnlineCollection) {
        val api = resolvedOnlineApi ?: return
        val key = artist.title.lowercase()
        if (!expandedArtists.add(key)) return

        val results = mutableListOf<OnlineCollection>()
        val seen = mutableSetOf(key)

        if (artist.browseId.isNotEmpty()) {
            runCatching {
                val page = api.page(artist.browseId)
                for (shelf in page.shelves) {
                    val lower = shelf.title.lowercase()
                    if (lower.contains("fans") || lower.contains("similar") || lower.contains("like")) {
                        for (c in shelf.collections) {
                            if (c.kind == CollectionKind.ARTIST && seen.add(c.title.lowercase())) {
                                results.add(c)
                                if (results.size >= 10) break
                            }
                        }
                    }
                    if (results.size >= 10) break
                }
            }
        }

        if (results.size < 10) {
            val queries = listOf(
                "${artist.title} fans also like",
                "${artist.title} similar artists",
                "${artist.title} radio artists",
            )
            for (q in queries) {
                if (results.size >= 10) break
                runCatching {
                    val list = api.searchCollections(q, CollectionKind.ARTIST)
                    for (c in list) {
                        if (seen.add(c.title.lowercase())) {
                            results.add(c)
                            if (results.size >= 10) break
                        }
                    }
                }
            }
        }

        val have = artists.mapTo(mutableSetOf()) { it.title.lowercase() }
        val toAdd = results.filter { !have.contains(it.title.lowercase()) }.take(10)
        if (toAdd.isEmpty()) return

        freshArtists.addAll(toAdd.map { it.title.lowercase() })
        val at = artists.indexOfFirst { it.title.equals(artist.title, ignoreCase = true) }
        val updated = artists.toMutableList()
        if (at >= 0) {
            updated.addAll(at + 1, toAdd)
        } else {
            updated.addAll(toAdd)
        }
        artists = updated
    }

    fun onSearchArtists(q: String) {
        artistQuery = q
        searchDebounceJob?.cancel()
        if (q.trim().length < 2) return
        searchDebounceJob = scope.launch {
            delay(400L)
            val r = searchArtists(q)
            if (r.isNotEmpty()) {
                val names = artists.mapTo(mutableSetOf()) { it.title.lowercase() }
                artists = r.filter { !names.contains(it.title.lowercase()) } + artists
            }
        }
    }

    fun back() {
        if (substep == 1) {
            reverseSubstep = true
            substep = 0
        } else {
            onBack?.invoke()
        }
    }

    fun next() {
        if (substep == 0) {
            reverseSubstep = false
            substep = 1
            scope.launch { loadArtists() }
            scope.launch { loadGenreArtists() }
        } else {
            scope.launch {
                persistTaste(taste.copy(seen = true))
                onDone?.invoke()
            }
        }
    }

    LaunchedEffect(Unit) {
        // Load previously persisted taste if any.
        val raw = resolvedJsonStore?.getString(AppJsonStore.Keys.ONLINE_TASTE)
        if (!raw.isNullOrBlank()) {
            runCatching { tasteJson.decodeFromString<OnlineTasteProfile>(raw) }
                .getOrNull()
                ?.let { loaded -> taste = loaded }
        }

        // Load top local genres and auto-pick them when taste.genres is empty.
        val g = topLocalValues(resolvedSongDao, 6) { song ->
            song.genre?.split(kGenreSplitRegex)
        }
        localGenres = g
        if (taste.genres.isEmpty() && g.isNotEmpty()) {
            persistTaste(taste.copy(genres = g))
        }

        // Preload artists while user is picking genres.
        loadArtists()
    }

    BackHandler(enabled = substep == 1 || onBack != null) {
        back()
    }

    val baseGenres = remember(localGenres) {
        localGenres + kBaseGenres.filterNot { g ->
            localGenres.any { l -> l.equals(g, ignoreCase = true) }
        }
    }
    val genreList = remember(baseGenres, expandedGenres.size) {
        baseGenres + expandedGenres.filterNot { it in baseGenres }
    }
    val shownGenres = remember(genreList, genreQuery) {
        val q = genreQuery.trim().lowercase()
        if (q.isEmpty()) genreList else genreList.filter { it.lowercase().contains(q) }
    }

    val displayedArtists = remember(artists, artistQuery) {
        val q = artistQuery.trim().lowercase()
        if (q.isEmpty()) artists else artists.filter { it.title.lowercase().contains(q) }
    }

    SetupSwitcher(
        targetState = substep,
        reverse = reverseSubstep,
        modifier = modifier.fillMaxSize(),
    ) { currentSubstep ->
        if (currentSubstep == 0) {
            SetupPage(
                step = steps?.first,
                expand = true,
                bottom = {
                    SetupBottomBar(
                        label = stringResource(R.string.setupContinue),
                        onBack = { back() },
                        onNext = { next() },
                    )
                },
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = stringResource(R.string.tasteGenresTitle),
                        style = setupTitleStyle(),
                        modifier = Modifier.padding(horizontal = AppSpacing.s12),
                    )
                    Spacer(Modifier.height(AppSpacing.s4))
                    Text(
                        text = stringResource(R.string.setupGenresDesc),
                        style = setupBody(),
                        modifier = Modifier.padding(horizontal = AppSpacing.s12),
                    )
                    Spacer(Modifier.height(AppSpacing.s16))
                    Column(
                        modifier = Modifier
                            .weight(4f)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(AppRadius.xl))
                            .background(kSetupCard),
                    ) {
                        Box(
                            modifier = Modifier.padding(
                                start = AppSpacing.s15,
                                top = AppSpacing.s15,
                                end = AppSpacing.s15,
                            ),
                        ) {
                            TasteSearchField(
                                value = genreQuery,
                                onValueChange = { genreQuery = it },
                                hint = stringResource(R.string.setupSearchGenre),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .fadeBottomEdge(),
                        ) {
                            if (shownGenres.isEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(
                                            horizontal = AppSpacing.s15,
                                            vertical = AppSpacing.s16,
                                        ),
                                    contentAlignment = Alignment.TopCenter,
                                ) {
                                    Text(
                                        text = stringResource(R.string.noResultsFound),
                                        textAlign = TextAlign.Center,
                                        style = setupBody(size = 14f),
                                    )
                                }
                            } else {
                                FlowRow(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .verticalScroll(rememberScrollState())
                                        .padding(
                                            horizontal = AppSpacing.s15,
                                            vertical = AppSpacing.s16,
                                        ),
                                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.s8),
                                    verticalArrangement = Arrangement.spacedBy(AppSpacing.s12),
                                ) {
                                    shownGenres.forEach { genre ->
                                        val picked = genre in taste.genres
                                        GenreChip(
                                            label = genre,
                                            picked = picked,
                                            onClick = {
                                                TouchHaptics.selection(view)
                                                scope.launch { toggleGenre(genre) }
                                                val sub = kSimilarGenres[genre]
                                                if (!picked && sub != null) {
                                                    for (item in sub) {
                                                        if (item !in expandedGenres) {
                                                            expandedGenres.add(item)
                                                        }
                                                    }
                                                }
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            SetupPage(
                step = steps?.second,
                title = stringResource(R.string.setupArtistsTitle),
                description = stringResource(R.string.setupArtistsDesc),
                expand = true,
                bottom = {
                    SetupBottomBar(
                        label = stringResource(R.string.setupAlmostThere),
                        onBack = { back() },
                        onNext = { next() },
                    )
                },
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(AppRadius.xl))
                        .background(AppColors.Grey14)
                        .padding(
                            start = AppSpacing.s15,
                            top = AppSpacing.s15,
                            end = AppSpacing.s15,
                        ),
                ) {
                    TasteSearchField(
                        value = artistQuery,
                        onValueChange = ::onSearchArtists,
                        hint = stringResource(R.string.setupSearchArtist),
                    )
                    Spacer(Modifier.height(AppSpacing.s16))
                    BoxWithConstraints(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    ) {
                        val count = (maxWidth.value / 110f).toInt().coerceIn(3, 8)
                        when {
                            loadingArtists && artists.isEmpty() -> {
                                LazyVerticalGrid(
                                    columns = GridCells.Fixed(count),
                                    userScrollEnabled = false,
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.s14),
                                    verticalArrangement = Arrangement.spacedBy(AppSpacing.s16),
                                ) {
                                    items(count * 4) {
                                        ArtistTile(
                                            picked = false,
                                            name = null,
                                            thumbnailUrl = null,
                                            isPlaceholder = true,
                                        )
                                    }
                                }
                            }

                            displayedArtists.isEmpty() && !loadingArtists -> {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = stringResource(R.string.noArtistsFound),
                                        style = setupBody(size = 14f),
                                    )
                                }
                            }

                            else -> {
                                LazyVerticalGrid(
                                    columns = GridCells.Fixed(count),
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .fadeBottomEdge(),
                                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.s14),
                                    verticalArrangement = Arrangement.spacedBy(AppSpacing.s16),
                                    contentPadding = PaddingValues(bottom = AppSpacing.s40),
                                ) {
                                    items(
                                        items = displayedArtists,
                                        key = { it.title.lowercase() },
                                    ) { artist ->
                                        val key = artist.title.lowercase()
                                        val picked = taste.hasArtist(artist.title)
                                        val isFresh = key in freshArtists
                                        val appearAnim = remember(key) {
                                            Animatable(if (isFresh && !reducedMotion) 0f else 1f)
                                        }
                                        LaunchedEffect(key, isFresh) {
                                            if (isFresh && !reducedMotion) {
                                                appearAnim.animateTo(
                                                    targetValue = 1f,
                                                    animationSpec = tween(
                                                        durationMillis = AppDurations.medium4,
                                                        easing = AppCurves.standard,
                                                    ),
                                                )
                                                freshArtists.remove(key)
                                            } else {
                                                freshArtists.remove(key)
                                                appearAnim.snapTo(1f)
                                            }
                                        }
                                        val t = appearAnim.value
                                        SetupPressable(
                                            onClick = {
                                                TouchHaptics.selection(view)
                                                val willBePicked = !picked
                                                scope.launch {
                                                    toggleArtist(
                                                        TasteArtist(
                                                            n = artist.title,
                                                            b = artist.browseId,
                                                            t = artist.thumbnail,
                                                        ),
                                                    )
                                                }
                                                if (willBePicked) {
                                                    scope.launch { expandSimilarArtists(artist) }
                                                }
                                            },
                                            modifier = Modifier
                                                .animateItem(
                                                    placementSpec = if (reducedMotion) {
                                                        null
                                                    } else {
                                                        tween(
                                                            durationMillis = AppDurations.medium4,
                                                            easing = AppCurves.standard,
                                                        )
                                                    },
                                                )
                                                .graphicsLayer {
                                                    alpha = t.coerceIn(0f, 1f)
                                                    val s = 0.85f + 0.15f * t
                                                    scaleX = s
                                                    scaleY = s
                                                },
                                        ) {
                                            ArtistTile(
                                                picked = picked,
                                                name = artist.title,
                                                thumbnailUrl = artist.thumbnail,
                                                isPlaceholder = false,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private suspend fun topLocalValues(
    songDao: SongDao?,
    limit: Int,
    extract: (com.looper.music.data.db.SongEntity) -> Iterable<String>?,
): List<String> {
    if (songDao == null) return emptyList()
    val counts = mutableMapOf<String, Int>()
    val songs = runCatching { songDao.getAllSongs() }.getOrDefault(emptyList())
    for (song in songs) {
        if (StorageAccess.isRemotePath(song.path)) continue
        val values = extract(song) ?: continue
        for (raw in values) {
            val k = raw.trim()
            if (k.isNotEmpty()) {
                counts[k] = (counts[k] ?: 0) + 1
            }
        }
    }
    return counts.entries
        .sortedByDescending { it.value }
        .take(limit)
        .map { it.key }
}

private suspend fun topLocalSingleValues(
    songDao: SongDao?,
    limit: Int,
    extractSingle: (com.looper.music.data.db.SongEntity) -> String?,
): List<String> = topLocalValues(songDao, limit) { song ->
    extractSingle(song)?.let { listOf(it) }
}

@Composable
private fun GenreChip(
    label: String,
    picked: Boolean,
    onClick: () -> Unit,
) {
    val bg by animateColorAsState(
        targetValue = if (picked) kSetupInner else kSetupInner.copy(alpha = 0f),
        animationSpec = tween(AppDurations.short4, easing = AppCurves.standard),
        label = "genreBg",
    )
    val borderColor = if (picked) AppColors.Grey2A else kSetupLine
    val checkAnim = remember { Animatable(if (picked) 1f else 0f) }

    LaunchedEffect(picked) {
        if (picked) {
            checkAnim.snapTo(0f)
            checkAnim.animateTo(
                targetValue = 1f,
                animationSpec = tween(AppDurations.short4, easing = AppCurves.overshoot),
            )
        } else {
            checkAnim.snapTo(0f)
        }
    }

    SetupPressable(onClick = onClick) {
        Row(
            modifier = Modifier
                .height(39.dp)
                .clip(RoundedCornerShape(8.5.dp))
                .background(bg)
                .border(1.dp, borderColor, RoundedCornerShape(8.5.dp))
                .padding(horizontal = AppSpacing.s14),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (picked) {
                val t = checkAnim.value
                Box(
                    modifier = Modifier
                        .padding(end = AppSpacing.s8)
                        .graphicsLayer {
                            scaleX = t
                            scaleY = t
                            alpha = t.coerceIn(0f, 1f)
                        },
                ) {
                    SetupCheck(checked = true, size = 16.dp)
                }
            }
            Text(
                text = label,
                style = setupBody(size = 15f, color = Color.White),
            )
        }
    }
}

@Composable
private fun TasteSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    hint: String,
) {
    var isFocused by remember { mutableStateOf(false) }
    val borderColor = if (isFocused) AppColors.Grey3A else AppColors.Grey2A
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.5.dp))
            .border(1.dp, borderColor, RoundedCornerShape(8.5.dp))
            .padding(horizontal = AppSpacing.s16, vertical = AppSpacing.s14),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.weight(1f)) {
            if (value.isEmpty()) {
                Text(
                    text = hint,
                    style = setupBody(size = 15f, color = AppColors.Grey80),
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                cursorBrush = SolidColor(kSetupAccent),
                textStyle = setupBody(size = 15f, color = Color.White),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { isFocused = it.isFocused },
            )
        }
        if (value.isNotEmpty()) {
            IconButton(
                onClick = { onValueChange("") },
                modifier = Modifier.size(20.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Clear",
                    tint = AppColors.Grey80,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

/** Grey rounded tile: round avatar with a check badge, name underneath. */
@Composable
private fun ArtistTile(
    picked: Boolean,
    name: String?,
    thumbnailUrl: String?,
    isPlaceholder: Boolean,
    modifier: Modifier = Modifier,
) {
    val bg by animateColorAsState(
        targetValue = if (picked) kSetupInner else kSetupInner.copy(alpha = 0f),
        animationSpec = tween(AppDurations.short4),
        label = "artistTileBg",
    )
    val checkScale by animateFloatAsState(
        targetValue = if (picked) 1f else 0f,
        animationSpec = tween(
            durationMillis = AppDurations.medium1,
            easing = if (picked) AppCurves.overshoot else AppCurves.easeIn,
        ),
        label = "artistCheckScale",
    )
    val borderColor = if (picked) AppColors.Grey2A else AppColors.Grey1A

    Column(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(101f / 116f)
            .clip(RoundedCornerShape(8.5.dp))
            .background(bg)
            .border(1.dp, borderColor, RoundedCornerShape(8.5.dp))
            .padding(
                start = AppSpacing.s6,
                top = AppSpacing.s14,
                end = AppSpacing.s6,
                bottom = AppSpacing.s12,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .width(66.dp)
                .height(60.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (isPlaceholder) {
                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF3B3B3B)),
                )
            } else {
                OptimizedImage(
                    imageUrl = thumbnailUrl,
                    width = 60.dp,
                    height = 60.dp,
                    borderRadius = CircleShape,
                    placeholder = {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color(0xFF3B3B3B), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Person,
                                contentDescription = null,
                                tint = AppColors.Grey80,
                                modifier = Modifier.size(28.dp),
                            )
                        }
                    },
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .graphicsLayer {
                        scaleX = checkScale
                        scaleY = checkScale
                    },
            ) {
                SetupCheck(checked = true, size = 16.dp)
            }
        }
        Spacer(Modifier.weight(1f))
        if (name != null) {
            Text(
                text = name,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                style = setupBody(size = 14f, color = Color.White, heightRatio = 1.2f),
            )
        }
    }
}

private fun Modifier.fadeBottomEdge(): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        drawRect(
            brush = Brush.verticalGradient(
                0.0f to Color.White,
                0.86f to Color.White,
                1.0f to Color.Transparent,
            ),
            blendMode = BlendMode.DstIn,
        )
    }
