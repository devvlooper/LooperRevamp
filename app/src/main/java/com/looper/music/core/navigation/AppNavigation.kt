package com.looper.music.core.navigation

import android.net.Uri
import com.looper.music.core.defaults.NavbarStyle
import com.looper.music.data.db.AlbumDao
import com.looper.music.data.db.AlbumEntity
import com.looper.music.data.db.ArtistDao
import com.looper.music.data.db.ArtistEntity
import com.looper.music.data.db.PlaylistEntity
import com.looper.music.data.db.SongDao
import com.looper.music.data.db.SongEntity
import com.looper.music.data.scanner.ArtistNames
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Type of local or smart collection opened in [NavRoute.CollectionDetail].
 */
@Serializable
enum class CollectionType(val id: String) {
    ALBUM("album"),
    ARTIST("artist"),
    PLAYLIST("playlist"),
    FOLDER("folder"),
    GENRE("genre"),
    ;

    companion object {
        fun fromId(id: String): CollectionType =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: ALBUM
    }
}

/**
 * Root shell tabs. [Search] is a root tab for all navbar styles except [NavbarStyle.Classic],
 * where Search is pushed as a route from the top bar.
 */
@Serializable
enum class RootTab(val id: String, val label: String) {
    Home("home", "Home"),
    Search("search", "Search"),
    Songs("songs", "Songs"),
    Library("library", "Library"),
    ;

    fun toNavRoute(): NavRoute = when (this) {
        Home -> NavRoute.Home
        Search -> NavRoute.Search
        Songs -> NavRoute.Songs
        Library -> NavRoute.Library
    }

    companion object {
        fun visibleTabs(navbarStyle: NavbarStyle): List<RootTab> =
            if (navbarStyle == NavbarStyle.Classic) {
                listOf(Home, Songs, Library)
            } else {
                listOf(Home, Search, Songs, Library)
            }

        fun fromId(id: String?): RootTab =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: Home
    }
}

/**
 * Typed navigation graph routes for Navigation Compose (`@Serializable` destinations)
 * along with deterministic string route helpers for deep-links and string-based graphs.
 */
@Serializable
sealed interface NavRoute {

    // -------------------------------------------------------------------------
    // 4 Root Tabs
    // -------------------------------------------------------------------------
    @Serializable
    data object Home : NavRoute

    @Serializable
    data object Search : NavRoute

    @Serializable
    data object Songs : NavRoute

    @Serializable
    data object Library : NavRoute

    // -------------------------------------------------------------------------
    // Push Routes
    // -------------------------------------------------------------------------
    @Serializable
    data class CollectionDetail(
        val type: CollectionType,
        val idOrName: String,
        val sourceFilter: String? = null,
        val heroTag: String? = null,
    ) : NavRoute

    @Serializable
    data object Favorites : NavRoute

    @Serializable
    data object Albums : NavRoute

    @Serializable
    data object Artists : NavRoute

    @Serializable
    data object Genres : NavRoute

    @Serializable
    data object Folders : NavRoute

    @Serializable
    data object RecentlyPlayed : NavRoute

    @Serializable
    data object Downloads : NavRoute

    @Serializable
    data object Playlists : NavRoute

    @Serializable
    data object Queue : NavRoute

    @Serializable
    data class OnlineCollection(
        val browseId: String,
        val title: String,
        val kind: String,
    ) : NavRoute

    @Serializable
    data class OnlineViewAll(
        val browseId: String,
        val title: String,
        val params: String? = null,
    ) : NavRoute

    @Serializable
    data object TasteProfiles : NavRoute

    @Serializable
    data object Sources : NavRoute

    @Serializable
    data object AccountManagement : NavRoute

    @Serializable
    data object Settings : NavRoute

    @Serializable
    data class SettingsCategory(
        val categoryId: String,
        val title: String,
    ) : NavRoute

    @Serializable
    data object Analyze : NavRoute

    @Serializable
    data object Equalizer : NavRoute

    @Serializable
    data class SongInfo(
        val songPath: String,
    ) : NavRoute

    @Serializable
    data object PlayerStylePicker : NavRoute

    @Serializable
    data object LyricsStylePicker : NavRoute

    @Serializable
    data object LyricsScreen : NavRoute

    @Serializable
    data object Account : NavRoute

    val isRootTab: Boolean
        get() = this is Home || this is Search || this is Songs || this is Library

    fun asRootTabOrNull(): RootTab? = when (this) {
        Home -> RootTab.Home
        Search -> RootTab.Search
        Songs -> RootTab.Songs
        Library -> RootTab.Library
        else -> null
    }

    /**
     * Converts this typed [NavRoute] into a URL-encoded route string.
     */
    fun toRouteString(): String = when (this) {
        Home -> RouteStrings.HOME
        Search -> RouteStrings.SEARCH
        Songs -> RouteStrings.SONGS
        Library -> RouteStrings.LIBRARY
        is CollectionDetail -> buildString {
            append("${RouteStrings.COLLECTION_DETAIL}/${Uri.encode(type.id)}/${Uri.encode(idOrName)}")
            val queryParts = buildList {
                sourceFilter?.let { add("sourceFilter=${Uri.encode(it)}") }
                heroTag?.let { add("heroTag=${Uri.encode(it)}") }
            }
            if (queryParts.isNotEmpty()) append("?${queryParts.joinToString("&")}")
        }
        Favorites -> RouteStrings.FAVORITES
        Albums -> RouteStrings.ALBUMS
        Artists -> RouteStrings.ARTISTS
        Genres -> RouteStrings.GENRES
        Folders -> RouteStrings.FOLDERS
        RecentlyPlayed -> RouteStrings.RECENTLY_PLAYED
        Downloads -> RouteStrings.DOWNLOADS
        Playlists -> RouteStrings.PLAYLISTS
        Queue -> RouteStrings.QUEUE
        is OnlineCollection ->
            "${RouteStrings.ONLINE_COLLECTION}/${Uri.encode(browseId)}/${Uri.encode(title)}/${Uri.encode(kind)}"
        is OnlineViewAll -> buildString {
            append("${RouteStrings.ONLINE_VIEW_ALL}/${Uri.encode(browseId)}/${Uri.encode(title)}")
            params?.let { append("?params=${Uri.encode(it)}") }
        }
        TasteProfiles -> RouteStrings.TASTE_PROFILES
        Sources -> RouteStrings.SOURCES
        AccountManagement -> RouteStrings.ACCOUNT_MANAGEMENT
        Settings -> RouteStrings.SETTINGS
        is SettingsCategory ->
            "${RouteStrings.SETTINGS_CATEGORY}/${Uri.encode(categoryId)}/${Uri.encode(title)}"
        Analyze -> RouteStrings.ANALYZE
        Equalizer -> RouteStrings.EQUALIZER
        is SongInfo -> "${RouteStrings.SONG_INFO}?songPath=${Uri.encode(songPath)}"
        PlayerStylePicker -> RouteStrings.PLAYER_STYLE_PICKER
        LyricsStylePicker -> RouteStrings.LYRICS_STYLE_PICKER
        LyricsScreen -> RouteStrings.LYRICS_SCREEN
        Account -> RouteStrings.ACCOUNT
    }

    object RouteStrings {
        const val HOME = "home"
        const val SEARCH = "search"
        const val SONGS = "songs"
        const val LIBRARY = "library"
        const val COLLECTION_DETAIL = "collection_detail"
        const val COLLECTION_DETAIL_PATTERN =
            "collection_detail/{type}/{idOrName}?sourceFilter={sourceFilter}&heroTag={heroTag}"
        const val FAVORITES = "favorites"
        const val ALBUMS = "albums"
        const val ARTISTS = "artists"
        const val GENRES = "genres"
        const val FOLDERS = "folders"
        const val RECENTLY_PLAYED = "recently_played"
        const val DOWNLOADS = "downloads"
        const val PLAYLISTS = "playlists"
        const val QUEUE = "queue"
        const val ONLINE_COLLECTION = "online_collection"
        const val ONLINE_COLLECTION_PATTERN = "online_collection/{browseId}/{title}/{kind}"
        const val ONLINE_VIEW_ALL = "online_view_all"
        const val ONLINE_VIEW_ALL_PATTERN = "online_view_all/{browseId}/{title}?params={params}"
        const val TASTE_PROFILES = "taste_profiles"
        const val SOURCES = "sources"
        const val ACCOUNT_MANAGEMENT = "account_management"
        const val SETTINGS = "settings"
        const val SETTINGS_CATEGORY = "settings_category"
        const val SETTINGS_CATEGORY_PATTERN = "settings_category/{categoryId}/{title}"
        const val ANALYZE = "analyze"
        const val EQUALIZER = "equalizer"
        const val SONG_INFO = "song_info"
        const val SONG_INFO_PATTERN = "song_info?songPath={songPath}"
        const val PLAYER_STYLE_PICKER = "player_style_picker"
        const val LYRICS_STYLE_PICKER = "lyrics_style_picker"
        const val LYRICS_SCREEN = "lyrics_screen"
        const val ACCOUNT = "account"
    }
}

/**
 * Resolved priority action for system back / predictive back presses.
 */
enum class BackAction {
    /** Priority 1: Collapse the expanded/fluid Now Playing player back to mini-bar. */
    COLLAPSE_PLAYER,

    /** Priority 2: Exit Home reorder mode or Songs/Search multi-select mode. */
    EXIT_SELECTION_OR_REORDER_MODE,

    /** Priority 3: Pop the top pushed sub-route from the navigation back stack. */
    POP_SUB_ROUTE,

    /** Priority 4: Rewind the root tab history stack (`Home <- Search/Songs/Library`). */
    REWIND_TAB,

    /** Priority 5a: First back press on Home; show "Press back again to exit" prompt. */
    SHOW_EXIT_PROMPT,

    /** Priority 5b: Second back press within [AppNavigationState.DOUBLE_BACK_EXIT_WINDOW_MS]; exit app. */
    EXIT_APP,
}

/**
 * Immutable navigation shell state holding the active root tab, the root tab history stack,
 * player expansion flag, and double-back-to-exit timestamp.
 */
data class AppNavigationState(
    val activeTab: RootTab = RootTab.Home,
    val tabHistory: List<RootTab> = emptyList(),
    val isPlayerExpanded: Boolean = false,
    val isInSelectionOrReorderMode: Boolean = false,
    val lastBackPressedAtMs: Long = 0L,
) {
    val canRewindTab: Boolean
        get() = tabHistory.isNotEmpty() || activeTab != RootTab.Home

    fun isWithinExitWindow(nowMs: Long): Boolean =
        lastBackPressedAtMs > 0L && (nowMs - lastBackPressedAtMs) <= DOUBLE_BACK_EXIT_WINDOW_MS

    companion object {
        const val DOUBLE_BACK_EXIT_WINDOW_MS = 2000L
    }
}

/**
 * Coordinates root tab history (`Home <- Search/Songs/Library`), back navigation priority order,
 * and the 2000ms double-back-to-exit window.
 */
@Singleton
class AppNavigationManager @Inject constructor() {

    private val _state = MutableStateFlow(AppNavigationState())
    val state: StateFlow<AppNavigationState> = _state.asStateFlow()

    /**
     * Switches to [tab], recording the previous tab on [AppNavigationState.tabHistory].
     * Selecting [RootTab.Home] clears tab history back to the root destination.
     */
    fun selectTab(tab: RootTab) {
        _state.update { current ->
            if (current.activeTab == tab) return@update current
            if (tab == RootTab.Home) {
                current.copy(
                    activeTab = RootTab.Home,
                    tabHistory = emptyList(),
                )
            } else {
                val updatedHistory = current.tabHistory
                    .filterNot { it == tab } + current.activeTab
                current.copy(
                    activeTab = tab,
                    tabHistory = updatedHistory,
                )
            }
        }
    }

    fun toggleTab(tab: RootTab) {
        if (_state.value.activeTab == tab) {
            rewindTab()
        } else {
            selectTab(tab)
        }
    }

    /**
     * Rewinds one step in [AppNavigationState.tabHistory] (falling back to [RootTab.Home]
     * if currently on another tab with empty history).
     *
     * @return true if the active tab changed; false if already at [RootTab.Home] with no history.
     */
    fun rewindTab(): Boolean {
        var rewound = false
        _state.update { current ->
            when {
                current.tabHistory.isNotEmpty() -> {
                    rewound = true
                    val prev = current.tabHistory.last()
                    current.copy(
                        activeTab = prev,
                        tabHistory = current.tabHistory.dropLast(1),
                    )
                }
                current.activeTab != RootTab.Home -> {
                    rewound = true
                    current.copy(activeTab = RootTab.Home)
                }
                else -> current
            }
        }
        return rewound
    }

    fun setPlayerExpanded(expanded: Boolean) {
        _state.update { it.copy(isPlayerExpanded = expanded) }
    }

    fun setSelectionOrReorderMode(active: Boolean) {
        _state.update { it.copy(isInSelectionOrReorderMode = active) }
    }

    fun resetExitTimer() {
        _state.update { it.copy(lastBackPressedAtMs = 0L) }
    }

    /**
     * Evaluates and applies the 5-step back navigation priority order:
     * 1. Collapse Fluid/Expanded Player
     * 2. Exit Home Reorder Mode or Songs/Search Multi-Select Mode
     * 3. Pop `NavController` sub-route (`hasSubRoute == true`)
     * 4. Rewind tab history stack (`Home <- Search/Songs/Library`)
     * 5. Double-back-to-exit (`2000ms` window)
     *
     * Callers are responsible for popping the NavController when [BackAction.POP_SUB_ROUTE]
     * is returned and collapsing the fluid player UI when [BackAction.COLLAPSE_PLAYER] is returned.
     */
    fun handleBack(
        hasSubRoute: Boolean,
        isPlayerExpandedOverride: Boolean? = null,
        isModeActiveOverride: Boolean? = null,
        nowMs: Long = System.currentTimeMillis(),
    ): BackAction {
        val current = _state.value
        val playerExpanded = isPlayerExpandedOverride ?: current.isPlayerExpanded
        if (playerExpanded) {
            _state.update { it.copy(isPlayerExpanded = false, lastBackPressedAtMs = 0L) }
            return BackAction.COLLAPSE_PLAYER
        }

        val modeActive = isModeActiveOverride ?: current.isInSelectionOrReorderMode
        if (modeActive) {
            _state.update { it.copy(isInSelectionOrReorderMode = false, lastBackPressedAtMs = 0L) }
            return BackAction.EXIT_SELECTION_OR_REORDER_MODE
        }

        if (hasSubRoute) {
            _state.update { it.copy(lastBackPressedAtMs = 0L) }
            return BackAction.POP_SUB_ROUTE
        }

        if (rewindTab()) {
            _state.update { it.copy(lastBackPressedAtMs = 0L) }
            return BackAction.REWIND_TAB
        }

        return if (current.isWithinExitWindow(nowMs)) {
            _state.update { it.copy(lastBackPressedAtMs = 0L) }
            BackAction.EXIT_APP
        } else {
            _state.update { it.copy(lastBackPressedAtMs = nowMs) }
            BackAction.SHOW_EXIT_PROMPT
        }
    }
}

/**
 * Resolved data payload for a [NavRoute.CollectionDetail] destination.
 */
data class CollectionDetailPayload(
    val route: NavRoute.CollectionDetail,
    val title: String,
    val subtitle: String? = null,
    val artPath: String? = null,
    val imageUrl: String? = null,
    val heroTag: String? = null,
    val songs: List<SongEntity> = emptyList(),
    val album: AlbumEntity? = null,
    val artist: ArtistEntity? = null,
    val playlist: PlaylistEntity? = null,
)

/**
 * Shared route-building and data-loading helpers for opening albums, artists, playlists,
 * folders, and genres as [NavRoute.CollectionDetail] destinations.
 */
object CollectionNavigation {

    fun albumRoute(
        albumName: String,
        sourceFilter: String? = null,
        heroTag: String? = null,
    ): NavRoute.CollectionDetail = NavRoute.CollectionDetail(
        type = CollectionType.ALBUM,
        idOrName = albumName,
        sourceFilter = sourceFilter,
        heroTag = heroTag,
    )

    fun albumRoute(
        album: AlbumEntity,
        sourceFilter: String? = null,
        heroTag: String? = null,
    ): NavRoute.CollectionDetail = albumRoute(
        albumName = album.name,
        sourceFilter = sourceFilter,
        heroTag = heroTag,
    )

    fun artistRoute(
        artistName: String,
        sourceFilter: String? = null,
        heroTag: String? = null,
    ): NavRoute.CollectionDetail = NavRoute.CollectionDetail(
        type = CollectionType.ARTIST,
        idOrName = artistName,
        sourceFilter = sourceFilter,
        heroTag = heroTag,
    )

    fun artistRoute(
        artist: ArtistEntity,
        sourceFilter: String? = null,
        heroTag: String? = null,
    ): NavRoute.CollectionDetail = artistRoute(
        artistName = artist.name,
        sourceFilter = sourceFilter,
        heroTag = heroTag,
    )

    fun playlistRoute(
        playlist: PlaylistEntity,
        sourceFilter: String? = null,
        heroTag: String? = null,
    ): NavRoute.CollectionDetail = NavRoute.CollectionDetail(
        type = CollectionType.PLAYLIST,
        idOrName = playlist.id.toString(),
        sourceFilter = sourceFilter,
        heroTag = heroTag,
    )

    fun folderRoute(
        folderPath: String,
        sourceFilter: String? = null,
        heroTag: String? = null,
    ): NavRoute.CollectionDetail = NavRoute.CollectionDetail(
        type = CollectionType.FOLDER,
        idOrName = folderPath,
        sourceFilter = sourceFilter,
        heroTag = heroTag,
    )

    fun genreRoute(
        genreName: String,
        sourceFilter: String? = null,
        heroTag: String? = null,
    ): NavRoute.CollectionDetail = NavRoute.CollectionDetail(
        type = CollectionType.GENRE,
        idOrName = genreName,
        sourceFilter = sourceFilter,
        heroTag = heroTag,
    )

    suspend fun loadAlbumDetail(
        album: AlbumEntity,
        songDao: SongDao,
        unknownArtist: String = ArtistNames.UNKNOWN,
        sourceFilter: String? = null,
        heroTag: String? = null,
    ): CollectionDetailPayload {
        val songs = songDao.getAllSongs().filter { song ->
            song.album.equals(album.name, ignoreCase = true)
        }
        return CollectionDetailPayload(
            route = albumRoute(album, sourceFilter = sourceFilter, heroTag = heroTag),
            title = album.name,
            subtitle = album.artist ?: unknownArtist,
            artPath = album.artPath,
            heroTag = heroTag,
            songs = songs,
            album = album,
        )
    }

    suspend fun loadArtistDetail(
        artist: ArtistEntity,
        songDao: SongDao,
        subtitle: String,
        sourceFilter: String? = null,
        heroTag: String? = null,
    ): CollectionDetailPayload {
        val allSongs = songDao.getAllSongs()
        val index = ArtistNames.fromTags(allSongs.map { it.artist })
        val songs = allSongs.filter { index.credits(it.artist, it.title, artist.name) }
        val imageUrl = artist.artistImageUrl
        val isLocalImage = imageUrl != null && !imageUrl.startsWith("http", ignoreCase = true)
        val isNetworkImage = imageUrl != null && imageUrl.startsWith("http", ignoreCase = true)
        return CollectionDetailPayload(
            route = artistRoute(artist, sourceFilter = sourceFilter, heroTag = heroTag),
            title = artist.name,
            subtitle = subtitle,
            artPath = if (isLocalImage) imageUrl else artist.artPath,
            imageUrl = if (isNetworkImage) imageUrl else null,
            heroTag = heroTag,
            songs = songs,
            artist = artist,
        )
    }

    suspend fun loadArtistNamedDetail(
        artistName: String,
        songDao: SongDao,
        artistDao: ArtistDao,
        albumDao: AlbumDao? = null,
        subtitle: String,
        fallbackArt: String? = null,
        sourceFilter: String? = null,
        heroTag: String? = null,
    ): CollectionDetailPayload {
        val existing = artistDao.getByName(artistName)
        if (existing != null) {
            return loadArtistDetail(
                artist = existing,
                songDao = songDao,
                subtitle = subtitle,
                sourceFilter = sourceFilter,
                heroTag = heroTag,
            )
        }
        val allSongs = songDao.getAllSongs()
        val index = ArtistNames.fromTags(allSongs.map { it.artist })
        val songs = allSongs.filter { index.credits(it.artist, it.title, artistName) }
        val art = fallbackArt
            ?: songs.firstOrNull { !it.artPath.isNullOrBlank() }?.artPath
            ?: albumDao?.getAll()?.firstOrNull { album ->
                album.artist.equals(artistName, ignoreCase = true) && !album.artPath.isNullOrBlank()
            }?.artPath
        return CollectionDetailPayload(
            route = artistRoute(artistName, sourceFilter = sourceFilter, heroTag = heroTag),
            title = artistName,
            subtitle = subtitle,
            artPath = art,
            heroTag = heroTag,
            songs = songs,
        )
    }
}

/**
 * Full 22-destination navigation item enum mirroring Dart's `NavItem` (`navigation_provider.dart`).
 */
enum class NavItem {
    home,
    songs,
    albums,
    artists,
    playlists,
    search,
    favorites,
    recentlyPlayed,
    lyrics,
    settings,
    collectionDetail,
    queue,
    genres,
    folders,
    history,
    mostPlayed,
    downloads,
    smartCollections,
    library,
    analyze,
    settingsCategory,
    account,
    ;

    fun toRootTabOrNull(): RootTab? = when (this) {
        home -> RootTab.Home
        search -> RootTab.Search
        songs -> RootTab.Songs
        library -> RootTab.Library
        else -> null
    }

    companion object {
        fun fromRootTab(tab: RootTab): NavItem = when (tab) {
            RootTab.Home -> home
            RootTab.Search -> search
            RootTab.Songs -> songs
            RootTab.Library -> library
        }
    }
}

/**
 * Immutable navigation state mirroring Dart's `NavigationState` (`navigation_provider.dart`).
 */
data class NavigationState(
    val activeItem: NavItem = NavItem.home,
    val collectionTitle: String? = null,
    val collectionSubtitle: String? = null,
    val collectionArt: String? = null,
    val collectionImageUrl: String? = null,
    val collectionHeroTag: String? = null,
    val collectionSongs: List<SongEntity> = emptyList(),
    val activePlaylist: PlaylistEntity? = null,
    val activeAlbum: AlbumEntity? = null,
    val activeArtist: ArtistEntity? = null,
    val settingsCategoryId: String? = null,
    val settingsCategoryTitle: String? = null,
    val history: List<NavigationState> = emptyList(),
    val isPlayerExpanded: Boolean = false,
)

/**
 * History-backed navigation controller mirroring Dart's `AppNavigation` (`navigation_provider.dart`).
 */
@Singleton
class AppNavigation @Inject constructor() {
    private val _state = MutableStateFlow(NavigationState())
    val state: StateFlow<NavigationState> = _state.asStateFlow()

    val current: NavigationState
        get() = _state.value

    fun setItem(item: NavItem) {
        _state.update { current ->
            if (current.activeItem == item) return@update current
            if (item == NavItem.home) {
                return@update NavigationState(activeItem = NavItem.home)
            }
            val newHistory = current.history + current.captureForHistory()
            NavigationState(
                activeItem = item,
                history = newHistory,
                isPlayerExpanded = current.isPlayerExpanded,
            )
        }
    }

    fun toggleItem(item: NavItem) {
        if (_state.value.activeItem == item) {
            goBack()
        } else {
            setItem(item)
        }
    }

    fun showCollection(
        title: String,
        subtitle: String? = null,
        art: String? = null,
        imageUrl: String? = null,
        heroTag: String? = null,
        songs: List<SongEntity> = emptyList(),
        playlist: PlaylistEntity? = null,
        album: AlbumEntity? = null,
        artist: ArtistEntity? = null,
    ) {
        _state.update { current ->
            if (current.activeItem == NavItem.collectionDetail &&
                current.collectionTitle == title
            ) {
                return@update current
            }
            val newHistory = current.history + current.captureForHistory()
            NavigationState(
                activeItem = NavItem.collectionDetail,
                collectionTitle = title,
                collectionSubtitle = subtitle,
                collectionArt = art,
                collectionImageUrl = imageUrl,
                collectionHeroTag = heroTag,
                collectionSongs = songs,
                activePlaylist = playlist,
                activeAlbum = album,
                activeArtist = artist,
                history = newHistory,
                isPlayerExpanded = current.isPlayerExpanded,
            )
        }
    }

    fun showSettingsCategory(id: String, title: String) {
        _state.update { current ->
            if (current.activeItem == NavItem.settingsCategory &&
                current.settingsCategoryId == id
            ) {
                return@update current
            }
            val newHistory = current.history + current.captureForHistory()
            NavigationState(
                activeItem = NavItem.settingsCategory,
                settingsCategoryId = id,
                settingsCategoryTitle = title,
                history = newHistory,
                isPlayerExpanded = current.isPlayerExpanded,
            )
        }
    }

    fun goBack() {
        _state.update { current ->
            if (current.history.isEmpty()) {
                NavigationState(activeItem = NavItem.home)
            } else {
                val previous = current.history.last()
                previous.copy(history = current.history.dropLast(1))
            }
        }
    }

    fun togglePlayerExpansion() {
        _state.update { it.copy(isPlayerExpanded = !it.isPlayerExpanded) }
    }

    fun setPlayerExpansion(expanded: Boolean) {
        _state.update { it.copy(isPlayerExpanded = expanded) }
    }

    private fun NavigationState.captureForHistory(): NavigationState = copy(history = emptyList())
}
