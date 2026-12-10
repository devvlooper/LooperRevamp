package com.looper.music.core.defaults

enum class RepeatMode(val value: Int) {
    Off(0),
    All(1),
    One(2);

    companion object {
        fun fromInt(value: Int): RepeatMode = entries.firstOrNull { it.value == value } ?: Off
    }
}

enum class PlayerStyle(val id: String, val label: String) {
    Immersive("immersive", "Immersive"),
    Vista("vista", "Vista"),
    Arc("arc", "Arc"),
    Card("card", "Card"),
    Disc("disc", "Disc"),
    Asymmetric("asymmetric", "Asymmetric"),
    Fullbleed("fullbleed", "Fullbleed"),
    Capsule("capsule", "Capsule"),
    M3Wavy("m3_wavy", "M3 Wavy"),
    M3Scallop("m3_scallop", "M3 Scallop"),
    M3Clover("m3_clover", "M3 Clover"),
    M3Burst("m3_burst", "M3 Burst"),
    Classic("classic", "Classic"),
    Linear("linear", "Studio");

    val isVista: Boolean
        get() = this == Vista || this == Immersive

    val isStudio: Boolean
        get() = this == Linear || isVista

    val isM3Expressive: Boolean
        get() = this == M3Wavy || this == M3Scallop || this == M3Clover || this == M3Burst

    val isClassic: Boolean
        get() = this == Classic

    val supportsArtScale: Boolean
        get() = this == Capsule || isM3Expressive

    val shapeSeed: Int
        get() = SHAPE_SEED_ORDER.indexOf(
            when (this) {
                Linear -> "studio"
                M3Wavy -> "m3wavy"
                M3Scallop -> "m3scallop"
                M3Clover -> "m3clover"
                M3Burst -> "m3burst"
                else -> id
            }
        ).coerceAtLeast(0)

    companion object {
        private val SHAPE_SEED_ORDER = listOf(
            "classic",
            "arc",
            "linear",
            "card",
            "disc",
            "asymmetric",
            "fullbleed",
            "capsule",
            "m3wavy",
            "m3scallop",
            "m3clover",
            "m3burst",
            "studio",
            "vista",
        )

        fun fromId(id: String): PlayerStyle = when (id.lowercase()) {
            "studio", "linear" -> Linear
            "box", "card" -> Card
            "m3wavy", "m3_wavy" -> M3Wavy
            "m3scallop", "m3_scallop" -> M3Scallop
            "m3clover", "m3_clover" -> M3Clover
            "m3burst", "m3_burst" -> M3Burst
            else -> entries.firstOrNull { it.id == id } ?: Immersive
        }
    }
}

enum class LyricsStyle(val id: String, val label: String) {
    Classic("classic", "Classic"),
    Arc("arc", "Arc"),
    Spatial("spatial", "Spatial"),
    Vinyl("vinyl", "Vinyl"),
    Editorial("editorial", "Editorial"),
    Karaoke("karaoke", "Karaoke"),
    Poster("poster", "Poster"),
    Oled("oled", "OLED"),
    M3("m3", "M3"),
    Timeline("timeline", "Timeline"),
    Zen("zen", "Zen"),
    BigType("carddeck", "Big Type");

    val hasOwnBackground: Boolean
        get() = when (this) {
            Oled, Vinyl, Editorial, Karaoke, M3, Timeline, Zen, BigType -> true
            Classic, Arc, Spatial, Poster -> false
        }

    val isSideLandscape: Boolean
        get() = when (this) {
            Classic, Arc, Spatial, Vinyl, Karaoke, Poster, M3, BigType -> true
            Editorial, Oled, Timeline, Zen -> false
        }

    val forcesActiveColor: Boolean
        get() = this == Vinyl || this == Oled

    companion object {
        fun fromId(id: String): LyricsStyle = when (id.lowercase()) {
            "bigtype", "carddeck" -> BigType
            else -> entries.firstOrNull { it.id == id } ?: Classic
        }
    }
}

enum class NavbarStyle(val id: String, val label: String) {
    Premium("premium", "Premium"),
    Classic("classic", "Classic"),
    Capsule("capsule", "Capsule"),
    Minimal("minimal", "Minimal"),
    Dock("dock", "Dock");

    companion object {
        fun fromId(id: String?): NavbarStyle = entries.firstOrNull { it.id == id } ?: Premium
    }
}

enum class MusicBarStyle(val id: String, val label: String) {
    Pill("pill", "Pill"),
    Sections("sections", "Sections"),
    ArtGlow("artglow", "Art Glow"),
    Bare("bare", "Bare");

    companion object {
        fun fromId(id: String?): MusicBarStyle = entries.firstOrNull { it.id == id } ?: Pill
    }
}

enum class AppBackgroundMode(val id: String, val label: String) {
    PureBlack("pure_black", "Pure Black"),
    Dark("dark", "Dark"),
    Blur("blur", "Blur"),
    Gradient("gradient", "Gradient");

    companion object {
        fun fromId(id: String?): AppBackgroundMode = entries.firstOrNull { it.id == id } ?: PureBlack
    }
}

enum class AppBlurStyle(val id: String, val label: String) {
    Classic("classic", "Classic"),
    Studio("studio", "Studio"),
    Vista("vista", "Vista"),
    Expressive("expressive", "Expressive");

    companion object {
        fun fromIdNullable(id: String?): AppBlurStyle? =
            if (id.isNullOrBlank()) null else entries.firstOrNull { it.id == id }

        fun fromId(id: String?): AppBlurStyle = fromIdNullable(id) ?: Classic

        fun nativeFor(style: PlayerStyle): AppBlurStyle = when {
            style.isVista -> Vista
            style.isM3Expressive -> Expressive
            style.isClassic -> Classic
            else -> Studio
        }
    }
}

enum class PlayerBackgroundMode(val id: String, val label: String) {
    Black("black", "Black"),
    Blur("blur", "Blur"),
    Accent("accent", "Accent");

    companion object {
        fun fromId(id: String?): PlayerBackgroundMode = entries.firstOrNull { it.id == id } ?: Blur
    }
}

enum class AnimatedArtworkMode(val id: String, val label: String) {
    Always("always", "Always"),
    WifiOnly("wifi_only", "Wi-Fi only"),
    Never("never", "Never");

    companion object {
        fun fromId(id: String?): AnimatedArtworkMode = when (id) {
            "wifiOnly", "wifi_only" -> WifiOnly
            "never" -> Never
            "always" -> Always
            else -> Always
        }
    }
}

enum class AnimatedArtworkSource(val id: String, val label: String) {
    Apple("apple", "Apple Music"),
    Youtube("youtube", "YouTube Music"),
    AppleThenYoutube("apple_then_youtube", "Apple, then YouTube");

    val usesApple: Boolean get() = this != Youtube
    val usesYoutube: Boolean get() = this != Apple

    companion object {
        fun fromId(id: String?): AnimatedArtworkSource = when (id) {
            "apple" -> Apple
            "youtube" -> Youtube
            "appleThenYoutube", "apple_then_youtube" -> AppleThenYoutube
            else -> AppleThenYoutube
        }
    }
}

enum class LyricsBgKind {
    Plain,
    AccentGradient,
    ArtworkColors,
    BlurredArtwork,
}

enum class LyricsSyncStyle(val id: String, val label: String) {
    Char("char", "Syllable / Word"),
    Word("word", "Word"),
    Line("line", "Line"),
    Plain("plain", "Plain");

    companion object {
        fun fromId(id: String?): LyricsSyncStyle = entries.firstOrNull { it.id == id } ?: Char
    }
}

enum class LyricLineTransition(val id: String, val label: String) {
    Cube("cube", "Cube"),
    Slide("slide", "Slide"),
    Fade("fade", "Fade");

    companion object {
        fun fromId(id: String?): LyricLineTransition = entries.firstOrNull { it.id == id } ?: Cube
    }
}

enum class LyricsAlignment(val id: String, val label: String) {
    Auto("auto", "Auto"),
    Left("left", "Left"),
    Center("center", "Center"),
    Right("right", "Right");

    companion object {
        fun fromId(id: String?): LyricsAlignment = entries.firstOrNull { it.id == id } ?: Auto
    }
}

enum class LyricsTextCase(val id: String, val label: String) {
    Auto("auto", "Auto"),
    Upper("upper", "UPPERCASE"),
    Lower("lower", "lowercase");

    companion object {
        fun fromId(id: String?): LyricsTextCase = entries.firstOrNull { it.id == id } ?: Auto
    }
}

enum class OnlineQuality(val id: String, val label: String) {
    High("high", "High"),
    Normal("normal", "Normal"),
    Low("low", "Low");

    companion object {
        fun fromId(id: String?): OnlineQuality = entries.firstOrNull { it.id == id } ?: High
    }
}

enum class SourceQuality(val id: String, val label: String) {
    Lossless("lossless", "Lossless"),
    High("high", "High"),
    Low("low", "Low");

    companion object {
        fun fromId(id: String?): SourceQuality = entries.firstOrNull { it.id == id } ?: Lossless
    }
}

enum class SongSortOption(val label: String) {
    TitleAZ("Title A–Z"),
    ArtistAZ("Artist A–Z"),
    AlbumAZ("Album A–Z"),
    DateAddedNewest("Recently Added"),
    DurationLongest("Duration"),
    MostPlayed("Most Played"),
}

/**
 * Full 9-mode song sort parity matching Flutter's `SongSortStrategy`.
 * Kept separate from [SongSortOption] so existing callers remain exhaustive.
 */
enum class LibrarySortOption(val index: Int, val label: String) {
    DateAdded(0, "Recently Added"),
    Title(1, "Title A–Z"),
    Artist(2, "Artist A–Z"),
    Album(3, "Album A–Z"),
    Duration(4, "Duration"),
    Year(5, "Year"),
    PlayCount(6, "Most Played"),
    LastPlayed(7, "Recently Played"),
    FullPlays(8, "Full Plays");

    fun toSongSortOption(): SongSortOption = when (this) {
        Title -> SongSortOption.TitleAZ
        Artist -> SongSortOption.ArtistAZ
        Album -> SongSortOption.AlbumAZ
        DateAdded, Year -> SongSortOption.DateAddedNewest
        Duration -> SongSortOption.DurationLongest
        PlayCount, LastPlayed, FullPlays -> SongSortOption.MostPlayed
    }

    companion object {
        fun fromIndex(index: Int): LibrarySortOption =
            entries.getOrElse(index) { DateAdded }

        fun fromSongSortOption(option: SongSortOption): LibrarySortOption = when (option) {
            SongSortOption.TitleAZ -> Title
            SongSortOption.ArtistAZ -> Artist
            SongSortOption.AlbumAZ -> Album
            SongSortOption.DateAddedNewest -> DateAdded
            SongSortOption.DurationLongest -> Duration
            SongSortOption.MostPlayed -> PlayCount
        }
    }
}

typealias SongSortStrategy = LibrarySortOption

enum class AlbumSortOption(val label: String) {
    NameAsc("Name A–Z"),
    NameDesc("Name Z–A"),
    DateAddedNewest("Recently Added"),
    DateAddedOldest("Oldest Added"),
    YearNewest("Newest Year"),
    YearOldest("Oldest Year"),
    SongCountDesc("Most Songs"),
    SongCountAsc("Fewest Songs"),
    MostPlayed("Most Played"),
    RecentlyPlayed("Recently Played");

    companion object {
        fun fromIndex(index: Int): AlbumSortOption = entries.getOrElse(index) { NameAsc }
    }
}

enum class ArtistSortOption(val label: String) {
    NameAsc("Name A–Z"),
    NameDesc("Name Z–A"),
    SongCountDesc("Most Songs"),
    SongCountAsc("Fewest Songs"),
    DateAddedNewest("Recently Added"),
    DateAddedOldest("Oldest Added"),
    MostPlayed("Most Played"),
    RecentlyPlayed("Recently Played");

    companion object {
        fun fromIndex(index: Int): ArtistSortOption = entries.getOrElse(index) { NameAsc }
    }
}

enum class GenreSortOption(val label: String) {
    NameAsc("Name A–Z"),
    NameDesc("Name Z–A"),
    SongCountDesc("Most Songs"),
    SongCountAsc("Fewest Songs"),
    DateAddedNewest("Recently Added"),
    DateAddedOldest("Oldest Added"),
    MostPlayed("Most Played"),
    RecentlyPlayed("Recently Played");

    companion object {
        fun fromIndex(index: Int): GenreSortOption = entries.getOrElse(index) { NameAsc }
    }
}

enum class CollectionSortOption(val label: String) {
    DefaultOrder("Default Order"),
    TitleAsc("Title A–Z"),
    TitleDesc("Title Z–A"),
    ArtistAsc("Artist A–Z"),
    AlbumAsc("Album A–Z"),
    Duration("Duration"),
    YearNewest("Newest Year"),
    YearOldest("Oldest Year"),
    TrackNumber("Track Number");

    companion object {
        fun fromIndex(index: Int): CollectionSortOption = entries.getOrElse(index) { DefaultOrder }
    }
}

enum class ProgressThumbStyle(val label: String) {
    Pill("Pill"),
    Round("Round"),
    None("None");

    companion object {
        fun fromIndex(index: Int): ProgressThumbStyle = entries.getOrElse(index) { Pill }
    }
}

data class ProgressBarStyle(
    val wave: Boolean = !AppDefaults.DISABLE_SQUIGGLE,
    val thickness: Float = AppDefaults.PROGRESS_BAR_THICKNESS,
    val waveHeight: Float = AppDefaults.PROGRESS_WAVE_HEIGHT,
    val waveLength: Float = AppDefaults.PROGRESS_WAVE_LENGTH,
    val waveSpeed: Float = AppDefaults.PROGRESS_WAVE_SPEED,
    val thumbStyle: ProgressThumbStyle = ProgressThumbStyle.Pill,
    val thumbWidth: Float = AppDefaults.PROGRESS_THUMB_WIDTH,
    val thumbHeight: Float = AppDefaults.PROGRESS_THUMB_HEIGHT,
    val thumbGap: Float = AppDefaults.PROGRESS_THUMB_GAP,
    val inactiveOpacity: Float = AppDefaults.PROGRESS_INACTIVE_OPACITY,
    val waveFromStart: Boolean = AppDefaults.PROGRESS_WAVE_FROM_START,
    val freezeWhenPaused: Boolean = AppDefaults.PROGRESS_FREEZE_WHEN_PAUSED,
    val growThumbOnDrag: Boolean = AppDefaults.PROGRESS_GROW_THUMB_ON_DRAG,
) {
    val squiggleWavelength: Float
        get() = waveLength / (2f * Math.PI.toFloat())

    fun clamped(): ProgressBarStyle = copy(
        thickness = finiteOr(thickness, AppDefaults.PROGRESS_BAR_THICKNESS).coerceIn(MIN_THICKNESS, MAX_THICKNESS),
        waveHeight = finiteOr(waveHeight, AppDefaults.PROGRESS_WAVE_HEIGHT).coerceIn(MIN_WAVE_HEIGHT, MAX_WAVE_HEIGHT),
        waveLength = finiteOr(waveLength, AppDefaults.PROGRESS_WAVE_LENGTH).coerceIn(MIN_WAVE_LENGTH, MAX_WAVE_LENGTH),
        waveSpeed = finiteOr(waveSpeed, AppDefaults.PROGRESS_WAVE_SPEED).coerceIn(MIN_WAVE_SPEED, MAX_WAVE_SPEED),
        thumbWidth = finiteOr(thumbWidth, AppDefaults.PROGRESS_THUMB_WIDTH).coerceIn(MIN_THUMB_WIDTH, MAX_THUMB_WIDTH),
        thumbHeight = finiteOr(thumbHeight, AppDefaults.PROGRESS_THUMB_HEIGHT).coerceIn(MIN_THUMB_HEIGHT, MAX_THUMB_HEIGHT),
        thumbGap = finiteOr(thumbGap, AppDefaults.PROGRESS_THUMB_GAP).coerceIn(MIN_THUMB_GAP, MAX_THUMB_GAP),
        inactiveOpacity = finiteOr(inactiveOpacity, AppDefaults.PROGRESS_INACTIVE_OPACITY).coerceIn(MIN_INACTIVE_OPACITY, MAX_INACTIVE_OPACITY),
    )

    private fun finiteOr(value: Float, fallback: Float): Float =
        if (value.isNaN() || value.isInfinite()) fallback else value

    companion object {
        const val MIN_THICKNESS = 3f
        const val MAX_THICKNESS = 14f
        const val MIN_WAVE_HEIGHT = 0.5f
        const val MAX_WAVE_HEIGHT = 6f
        const val MIN_WAVE_LENGTH = 16f
        const val MAX_WAVE_LENGTH = 80f
        const val MIN_WAVE_SPEED = 0f
        const val MAX_WAVE_SPEED = 0.3f
        const val MIN_THUMB_WIDTH = 2f
        const val MAX_THUMB_WIDTH = 10f
        const val MIN_THUMB_HEIGHT = 8f
        const val MAX_THUMB_HEIGHT = 28f
        const val MIN_THUMB_GAP = 0f
        const val MAX_THUMB_GAP = 10f
        const val MIN_INACTIVE_OPACITY = 0.05f
        const val MAX_INACTIVE_OPACITY = 0.4f

        val DEFAULT = ProgressBarStyle()
    }
}

enum class QualityBadgeLook(val label: String) {
    Pill("Pill"),
    Outlined("Outlined"),
    Text("Text");

    companion object {
        fun fromIndex(index: Int): QualityBadgeLook = entries.getOrElse(index) { Pill }
    }
}

enum class QualityBadgeIcon(val label: String) {
    None("None"),
    AudioLines("Audio Lines"),
    Waveform("Waveform"),
    Disc("Disc"),
    Headphones("Headphones"),
    Sparkles("Sparkles"),
    Gem("Gem"),
    Ribbon("Ribbon");

    companion object {
        fun fromIndex(index: Int): QualityBadgeIcon = entries.getOrElse(index) { Headphones }
    }
}

enum class QualityBadgeColors(val label: String) {
    White("White"),
    Theme("Theme"),
    ByQuality("By Quality");

    companion object {
        fun fromIndex(index: Int): QualityBadgeColors = entries.getOrElse(index) { White }
    }
}

enum class QualityBadgeShape(val label: String) {
    Pill("Pill"),
    Rounded("Rounded"),
    Square("Square");

    companion object {
        fun fromIndex(index: Int): QualityBadgeShape = entries.getOrElse(index) { Rounded }
    }
}

enum class QualityBadgeLayout(val label: String) {
    Details("Details"),
    Name("Name");

    companion object {
        fun fromIndex(index: Int): QualityBadgeLayout = entries.getOrElse(index) { Details }
    }
}

enum class QualityBadgeSeparator(val glyph: String, val label: String) {
    Dot(" • ", "Bullet"),
    Middot(" · ", "Middot"),
    Bar(" | ", "Bar"),
    Slash(" / ", "Slash");

    companion object {
        fun fromIndex(index: Int): QualityBadgeSeparator = entries.getOrElse(index) { Bar }
    }
}

enum class QualityBadgeField(val label: String) {
    Tier("Quality Tier"),
    Codec("Codec"),
    BitDepth("Bit Depth"),
    SampleRate("Sample Rate"),
    Bitrate("Bitrate"),
    Channels("Channels");

    val bitMask: Int get() = 1 shl ordinal
}

data class QualityBadgeConfig(
    val look: QualityBadgeLook = QualityBadgeLook.Pill,
    val icon: QualityBadgeIcon = QualityBadgeIcon.Headphones,
    val colors: QualityBadgeColors = QualityBadgeColors.White,
    val separator: QualityBadgeSeparator = QualityBadgeSeparator.Bar,
    val shape: QualityBadgeShape = QualityBadgeShape.Rounded,
    val layout: QualityBadgeLayout = QualityBadgeLayout.Details,
    val fields: Int = DEFAULT_FIELDS,
) {
    val separatorGlyph: String get() = separator.glyph

    fun shows(field: QualityBadgeField): Boolean = (fields and field.bitMask) != 0

    fun withField(field: QualityBadgeField, enabled: Boolean): QualityBadgeConfig {
        val next = if (enabled) fields or field.bitMask else fields and field.bitMask.inv()
        return if ((next and ALL_FIELDS) == 0) this else copy(fields = next and ALL_FIELDS)
    }

    companion object {
        val ALL_FIELDS: Int = (1 shl QualityBadgeField.entries.size) - 1
        const val DEFAULT_FIELDS: Int = 0x1F
        val DEFAULT = QualityBadgeConfig()

        fun fromIndices(
            look: Int,
            icon: Int,
            colors: Int,
            separator: Int,
            shape: Int,
            layout: Int,
            fields: Int,
        ): QualityBadgeConfig {
            val sanitizedFields = if ((fields and ALL_FIELDS) == 0) DEFAULT_FIELDS else (fields and ALL_FIELDS)
            return QualityBadgeConfig(
                look = QualityBadgeLook.fromIndex(look),
                icon = QualityBadgeIcon.fromIndex(icon),
                colors = QualityBadgeColors.fromIndex(colors),
                separator = QualityBadgeSeparator.fromIndex(separator),
                shape = QualityBadgeShape.fromIndex(shape),
                layout = QualityBadgeLayout.fromIndex(layout),
                fields = sanitizedFields,
            )
        }
    }
}

typealias QualityBadgeStyle = QualityBadgeConfig

enum class ArtworkVisualizerType(val label: String) {
    None("None"),
    Aura("Aura"),
    Ring("Ring"),
    Wave("Wave"),
    Bars("Bars"),
    Breathing("Breathing");

    companion object {
        fun fromIndex(index: Int): ArtworkVisualizerType = entries.getOrElse(index) { None }
    }
}

enum class ArtworkVisualizerIntensity(val gain: Float, val label: String) {
    Subtle(0.6f, "Subtle"),
    Normal(1.0f, "Normal"),
    Strong(1.5f, "Strong");

    companion object {
        fun fromIndex(index: Int): ArtworkVisualizerIntensity = entries.getOrElse(index) { Normal }
    }
}

enum class ArtworkVisualizerColorMode(val label: String) {
    Artwork("Artwork"),
    Theme("Theme"),
    White("White");

    companion object {
        fun fromIndex(index: Int): ArtworkVisualizerColorMode = entries.getOrElse(index) { Artwork }
    }
}

typealias ArtworkVisualizerColors = ArtworkVisualizerColorMode

data class ArtworkVisualizerConfig(
    val type: ArtworkVisualizerType = ArtworkVisualizerType.None,
    val intensity: ArtworkVisualizerIntensity = ArtworkVisualizerIntensity.Normal,
    val colorMode: ArtworkVisualizerColorMode = ArtworkVisualizerColorMode.Artwork,
    val syncMs: Int = DEFAULT_SYNC_MS,
) {
    val gain: Float get() = intensity.gain

    companion object {
        const val DEFAULT_SYNC_MS = 150
        const val MIN_SYNC_MS = 0
        const val MAX_SYNC_MS = 600

        val DEFAULT = ArtworkVisualizerConfig()

        fun fromIndices(
            type: Int,
            intensity: Int,
            colorMode: Int,
            syncMs: Int,
        ): ArtworkVisualizerConfig = ArtworkVisualizerConfig(
            type = ArtworkVisualizerType.fromIndex(type),
            intensity = ArtworkVisualizerIntensity.fromIndex(intensity),
            colorMode = ArtworkVisualizerColorMode.fromIndex(colorMode),
            syncMs = syncMs.coerceIn(MIN_SYNC_MS, MAX_SYNC_MS),
        )
    }
}

typealias ArtworkVisualizerStyle = ArtworkVisualizerConfig

data class ContentRegion(val code: String, val name: String)

data class AppLanguageOption(val code: String, val displayName: String)

object AppLinks {
    const val GITHUB_REPO = "https://github.com/devvlooper/LooperMusic"
    const val GITHUB_RELEASES_API = "https://api.github.com/repos/devvlooper/LooperMusic/releases/latest"
    const val GITHUB_MEDIA_BUILDS_API = "https://api.github.com/repos/devvlooper/LooperMusic/contents/media"
    const val GITHUB_MEDIA_RAW = "https://raw.githubusercontent.com/devvlooper/LooperMusic/main/media"
    const val REMOTE_SUPPORT_CONFIG = "$GITHUB_MEDIA_RAW/support.json"
    const val REMOTE_MESSAGES = "$GITHUB_MEDIA_RAW/messages.json"
    const val GITHUB_MEDIA_BUILDS_WEB = "https://github.com/devvlooper/LooperMusic/tree/main/media"
    const val GITHUB_CONTRIBUTORS_API = "https://api.github.com/repos/devvlooper/LooperMusic/contributors"
    const val GITHUB_STATS_REPO_API = "https://api.github.com/repos/devvlooper/LooperMusic"
    const val GITHUB_RELEASES_WEB = "https://github.com/devvlooper/LooperMusic/releases"
    const val PLAY_STORE_WEB = "https://play.google.com/store/apps/details?id=com.looper.player"

    const val SOCIAL_DISCORD = "https://discord.gg/9nFHhg94wn"
    const val SOCIAL_GITHUB = "https://github.com/devvlooper/LooperMusic"
    const val SOCIAL_TELEGRAM = "https://t.me/looperPlayer"
    const val KO_FI = "https://ko-fi.com/L2L124TL7L"
    const val UPI = ""
}

object AppDefaults {
    // =========================================================================
    // Orders & Catalogs
    // =========================================================================
    val defaultHomeSectionOrder = listOf(
        "quick_picks",
        "online_feed",
        "online_artists",
        "online_more",
        "playlists",
        "songs",
        "albums",
        "artists",
        "genres",
        "recent",
    )

    val defaultDesktopHomeSectionOrder = listOf(
        "quick_picks",
        "playlists",
        "recently_played",
        "featured_artists",
        "albums",
        "genres",
        "artists",
    )

    val defaultLyricsProviderOrder = listOf(
        "LRC.RED",
        "LYRICSPLUS",
        "AMLL",
        "NETEASE",
        "KUGOU",
        "MUSIXMATCH",
        "LYRICIFY",
        "BETTERLYRICS",
        "SIMPMUSIC",
        "PAXSENIX",
        "BINILYRICS",
        "UNISON",
        "BETTERLYRICS_QQ",
        "LRCLIB",
        "YTMUSIC",
        "YT_CAPTIONS",
        "GENIUS",
        "AZLYRICS",
        "LYRICSMINT",
        "LYRICFIND",
        "LYRICSOVH",
    )

    val defaultNavTabsOrder = listOf("home", "songs", "library")

    val defaultSettingsCategoriesOrder = listOf(
        "theme",
        "now_playing",
        "lyrics",
        "audio_playback",
        "online",
        "library",
        "playback",
        "about",
        "support_us",
    )

    val defaultStreamClientOrder = listOf(
        "VISIONOS",
        "ANDROID_VR",
        "IOS",
        "yt-dlp",
    )

    val selectableFontFamilies = listOf(
        "Jost",
        "Stack Sans Text",
        "DM Sans",
        "Poppins",
        "Space Grotesk",
        "Plus Jakarta Sans",
        "Sora",
        "Google Sans",
    )

    val defaultAvatarAssets = listOf(
        "looper_mark.svg",
        "buds.svg",
        "car.svg",
        "cat.svg",
        "rabit.svg",
        "looper_player_logo.svg",
        "looper_player_logo_NB.svg",
        "logo_full.svg",
        "logo_full_music.svg",
        "logo.png",
    )

    val supportedLanguages = listOf(
        AppLanguageOption("", "System Default"),
        AppLanguageOption("en", "English"),
        AppLanguageOption("es", "Español"),
        AppLanguageOption("fr", "Français"),
        AppLanguageOption("de", "Deutsch"),
        AppLanguageOption("pt", "Português"),
        AppLanguageOption("ru", "Русский"),
        AppLanguageOption("it", "Italiano"),
        AppLanguageOption("zh", "中文"),
        AppLanguageOption("ja", "日本語"),
        AppLanguageOption("ko", "한국어"),
        AppLanguageOption("ar", "العربية"),
        AppLanguageOption("tr", "Türkçe"),
        AppLanguageOption("nl", "Nederlands"),
        AppLanguageOption("hi", "हिन्दी"),
    )

    val contentRegions = listOf(
        ContentRegion("US", "United States"),
        ContentRegion("IN", "India"),
        ContentRegion("GB", "United Kingdom"),
        ContentRegion("CA", "Canada"),
        ContentRegion("AU", "Australia"),
        ContentRegion("DE", "Germany"),
        ContentRegion("FR", "France"),
        ContentRegion("JP", "Japan"),
        ContentRegion("KR", "South Korea"),
        ContentRegion("BR", "Brazil"),
        ContentRegion("MX", "Mexico"),
        ContentRegion("ES", "Spain"),
        ContentRegion("IT", "Italy"),
        ContentRegion("NL", "Netherlands"),
        ContentRegion("SE", "Sweden"),
        ContentRegion("NO", "Norway"),
        ContentRegion("DK", "Denmark"),
        ContentRegion("FI", "Finland"),
        ContentRegion("PL", "Poland"),
        ContentRegion("RU", "Russia"),
        ContentRegion("TR", "Turkey"),
        ContentRegion("ID", "Indonesia"),
        ContentRegion("PH", "Philippines"),
        ContentRegion("VN", "Vietnam"),
        ContentRegion("TH", "Thailand"),
        ContentRegion("MY", "Malaysia"),
        ContentRegion("SG", "Singapore"),
        ContentRegion("NZ", "New Zealand"),
        ContentRegion("IE", "Ireland"),
        ContentRegion("AT", "Austria"),
        ContentRegion("CH", "Switzerland"),
        ContentRegion("BE", "Belgium"),
        ContentRegion("PT", "Portugal"),
        ContentRegion("AR", "Argentina"),
        ContentRegion("CL", "Chile"),
        ContentRegion("CO", "Colombia"),
        ContentRegion("ZA", "South Africa"),
        ContentRegion("AE", "United Arab Emirates"),
        ContentRegion("SA", "Saudi Arabia"),
        ContentRegion("EG", "Egypt"),
        ContentRegion("NG", "Nigeria"),
        ContentRegion("KE", "Kenya"),
        ContentRegion("PK", "Pakistan"),
        ContentRegion("BD", "Bangladesh"),
        ContentRegion("LK", "Sri Lanka"),
        ContentRegion("NP", "Nepal"),
    )

    val quickAccentSwatches = listOf(
        0xFFFFFFFF.toInt(), // White
        0xFF41C25E.toInt(), // Green
        0xFFF7EAA6.toInt(), // Yellow / Gold Pale
        0xFF448AFF.toInt(), // Blue Accent
    )

    // =========================================================================
    // Playback & Audio Defaults
    // =========================================================================
    const val VOLUME = 1.0f
    const val SHUFFLE = false
    const val REPEAT_MODE = 0
    const val AUDIO_FOCUS = true
    const val AUDIO_FOCUS_REQUEST_ON_PLAY = true
    const val AUDIO_FOCUS_RELEASE_ON_PAUSE = true
    const val AUDIO_FOCUS_STOP_ON_OTHER_SESSION = true
    const val AUDIO_FOCUS_RESTART_ON_GAIN = true
    const val STOP_ON_TASK_REMOVED = true
    const val PERSIST_QUEUE = false
    const val SEARCH_PLAYS_ONLY_SONG = false
    const val KEEP_SONG_PROGRESS = false
    const val FADE_PLAY_PAUSE_STOP = true
    const val PLAY_PAUSE_STOP_FADE_MS = 150
    const val PLAY_PAUSE_STOP_FADE_LENGTH = PLAY_PAUSE_STOP_FADE_MS
    const val RESUME_AFTER_CALL = true
    const val PAUSE_ON_DUCK = false
    const val RESUME_ON_BLUETOOTH_CONNECT = false
    const val RESUME_ON_START = false
    const val PERMANENT_AUDIO_FOCUS_CHANGE = false
    const val ENABLE_AUDIO_CACHE = true
    const val AUDIO_CACHE_SIZE_MB = 200
    const val AUDIO_CACHE_SECS = 120
    const val AUDIO_BACK_CACHE_SIZE_MB = 100
    const val EXCLUSIVE_HARDWARE_MODE = false
    const val EQUALIZER_ENABLED = false
    const val EQUALIZER_GLOBAL_MODE = true
    const val FIRST_TIME_EQUALIZER = true

    const val DEFAULT_SONG_SORT_STRATEGY_INDEX = 0
    const val DEFAULT_SORT_ASCENDING = false
    const val DEFAULT_ALBUM_SORT_OPTION_INDEX = 0
    const val DEFAULT_ARTIST_SORT_OPTION_INDEX = 0
    const val DEFAULT_GENRE_SORT_OPTION_INDEX = 0
    const val DEFAULT_COLLECTION_SORT_OPTION_INDEX = 0

    // =========================================================================
    // Crossmix & Transitions Defaults
    // =========================================================================
    const val CROSSFADE_ENABLED = false
    const val CROSSMIX_DURATION_SECONDS = 6.0f
    const val CROSSMIX_MIN_DURATION_SECONDS = 1.0f
    const val CROSSMIX_MAX_DURATION_SECONDS = 12.0f
    const val CROSSMIX_SMART_TRANSITIONS = true
    const val CROSSMIX_BEAT_MIXING = true

    // =========================================================================
    // Theme, UI, Blur & Display Defaults
    // =========================================================================
    const val LANGUAGE = "en"
    const val DARK_THEME = true
    const val ENABLE_DYNAMIC_THEMING = false
    const val DYNAMIC_ACCENT_COLOR = true
    const val SAVE_DYNAMIC_COLOR = true
    const val ACCENT_COLOR = 0xFFFFFFFF.toInt()
    const val DEFAULT_ACCENT_VIBRANCY = 0.3f
    const val ACCENT_VIBRANCY_BOOST = 1.0f
    const val DISABLE_BLUR = true
    const val ALWAYS_BLUR_SHEETS = false
    const val BLUR_MUSIC_BAR = false
    const val BLUR_NAVBAR = false
    const val PILL_MUSIC_BAR = true
    const val FROSTED_MUSIC_BAR = true
    const val CLASSIC_NAVBAR = false
    const val MUSIC_BAR_STYLE = "pill"
    const val NAVBAR_STYLE = "premium"
    const val APP_BACKGROUND_MODE = "pure_black"
    const val SHOW_CACHED_SONGS = true
    const val STATUS_BAR_BLUR = false
    const val PAGE_HEADER_BLUR = true
    const val PLAYER_DYNAMIC_BACKGROUND = true
    const val KEEP_BACKGROUND_GRADIENT = false
    const val ANIMATE_BACKGROUND_GRADIENT = false
    const val ENABLE_PLAYER_GRADIENT = true
    const val ANIMATE_PLAYER_GRADIENT = true
    const val SEGMENTED_UTILITY_BUTTONS = false
    const val PLAYER_LYRIC_LINE = true
    const val PLAYER_LYRIC_LINE_TRANSITION = "cube"
    const val PLAYER_STYLE = "immersive"
    const val PLAYER_STYLE_ACCENT = false
    const val M3_STYLED_ICONS = false
    const val CARD_BLACK_BACKGROUND = false
    const val CARD_ACCENT_BACKGROUND = false
    const val CARD_ACCENT_COLORS = false
    const val FULL_ACCENT_COLORS = false
    const val PLAYER_STYLE_BLUR = true
    const val PLAYER_ART_SCALE = 1.0f
    const val SHOW_ALBUM_NEXT_TO_ARTIST = true
    const val SHOW_ALBUM_IN_QUICK_PICKS = true
    const val DISABLE_HAPTICS = false
    const val HAPTIC_STRENGTH = 0

    const val HOME_DARKNESS = 0.35f
    const val SONGS_DARKNESS = 0.72f
    const val LIBRARY_DARKNESS = 0.72f
    const val MUSIC_DARKNESS = 0.39f
    const val LYRICS_DARKNESS = 0.35f

    const val STATUS_BAR_BLUR_INTENSITY = 3.0f
    const val HEADER_BLUR_INTENSITY = 24.0f
    const val MUSIC_BAR_BLUR_INTENSITY = 16.0f
    const val NAVBAR_BLUR_INTENSITY = 3.0f
    const val SHEET_BLUR_INTENSITY = 16.0f
    const val PLAYER_BLUR_INTENSITY = 18.0f
    const val LYRICS_BLUR_INTENSITY = 20.0f

    const val DEFAULT_DESKTOP_BACKGROUND_DARKNESS = 0.92f
    const val BG_BRIGHTNESS = 0.5f
    const val BG_OPACITY = 0.3f
    const val DESKTOP_UI_SCALE = 1.0f
    const val UI_SCALE = 1.0f
    const val LYRICS_FONT_SCALE = 1.0f
    const val KEEP_SCREEN_AWAKE = true
    const val FORCE_HIGH_REFRESH_RATE = true
    const val LIKE_CELEBRATION_ANIMATION = true
    const val SHOW_REMAINING_TIME = false
    const val SHOW_PERFORMANCE_OPTIMIZER = false
    const val SHOW_HOME_ARTISTS = true
    const val SHOW_HOME_ALBUMS = false
    const val SHOW_HOME_GENRES = true
    const val SHOW_HOME_RECENT = true
    const val SHOW_HOME_PLAYLISTS = true
    const val ARTIST_GROUP_BY_ALBUM = true
    const val ENABLE_SLIDE_GESTURE = true

    // =========================================================================
    // Fonts & Typography Defaults
    // =========================================================================
    const val USE_NEW_FONT = true
    const val CUSTOM_FONT_FAMILY = "DM Sans"
    const val APP_FONT_FAMILY = "DM Sans"
    const val CUSTOM_FONT_WEIGHT = 400
    const val CUSTOM_FONT_WEIGHT_DELTA = 0
    const val LETTER_SPACING_PERCENT = -2.0f
    const val USE_NEW_FONT_LYRICS = true
    val CUSTOM_FONT_FAMILY_LYRICS: String? = null
    const val CUSTOM_FONT_WEIGHT_LYRICS = "Normal"
    const val CUSTOM_FONT_WEIGHT_LYRICS_DELTA = 0
    const val ACTIVE_LYRICS_FONT_WEIGHT_DELTA = 0
    const val LYRICS_WEIGHT_OVERRIDE = 0
    const val LYRICS_ITALIC = false
    const val LYRICS_LINE_SPACING = 1.0f
    const val LYRICS_TEXT_CASE = "auto"

    // =========================================================================
    // Lyrics Defaults
    // =========================================================================
    const val DYNAMIC_LYRICS = false
    const val BLURRED_ARTWORK_FOR_LYRICS = true
    const val DYNAMIC_COLOR_ACTIVE_LYRICS = true
    const val ACTIVE_LYRICS_INTENSITY = 0.7f
    const val DEFAULT_INACTIVE_LYRICS_OPACITY = 0.35f
    const val LYRICS_NO_LINE_GROUPING = false
    const val SHOW_LYRICS_TRANSLATION = false
    const val SHOW_LYRICS_ROMANIZATION = false
    const val LYRICS_OWN_BACKGROUND = false
    const val ENABLE_LYRICS_GRADIENT = true
    const val AMBIENT_COLOR_BACKGROUND = true
    const val LYRICS_ALIGNMENT = "auto"
    const val LYRICS_SYNC_STYLE = "char"
    const val LYRICS_STYLE = "classic"
    const val DEFAULT_LYRICS_OFFSET_MS = 200
    const val DEFAULT_LYRICS_OFFSET_MS_V2 = 200
    const val DEFAULT_LYRICS_PROVIDER = "lrc.red"
    const val AUTO_LYRICS_FALLBACK = true
    const val LYRICS_GESTURE_TUTORIAL_SEEN = false

    // =========================================================================
    // Progress Bar Style Defaults
    // =========================================================================
    const val PROGRESS_BAR_THICKNESS = 6.0f
    const val PROGRESS_WAVE_HEIGHT = 4.0f
    const val PROGRESS_WAVE_LENGTH = 45.0f
    const val PROGRESS_WAVE_SPEED = 0.05f
    const val PROGRESS_THUMB_STYLE = 0
    const val PROGRESS_THUMB_WIDTH = 6.0f
    const val PROGRESS_THUMB_HEIGHT = 16.0f
    const val PROGRESS_THUMB_GAP = 7.25f
    const val PROGRESS_INACTIVE_OPACITY = 0.23f
    const val PROGRESS_WAVE_FROM_START = false
    const val PROGRESS_FREEZE_WHEN_PAUSED = false
    const val PROGRESS_GROW_THUMB_ON_DRAG = true
    const val DISABLE_SQUIGGLE = false
    const val DISABLE_ANIMATED_DURATION = false

    // =========================================================================
    // Artwork Visualizer Defaults
    // =========================================================================
    const val ARTWORK_VISUALIZER_TYPE = 0
    const val ARTWORK_VISUALIZER_INTENSITY = 1
    const val ARTWORK_VISUALIZER_COLORS = 0
    const val ARTWORK_VISUALIZER_SYNC_MS = 150

    // =========================================================================
    // Quality Badge Defaults
    // =========================================================================
    const val SHOW_QUALITY_BADGE = true
    const val QUALITY_BADGE_LOOK = 0
    const val QUALITY_BADGE_ICON = 4
    const val QUALITY_BADGE_COLORS = 0
    const val QUALITY_BADGE_SEPARATOR = 2
    const val QUALITY_BADGE_SHAPE = 1
    const val QUALITY_BADGE_LAYOUT = 0
    const val QUALITY_BADGE_FIELDS = 0x1F

    // =========================================================================
    // Online, Streaming & Sources Defaults
    // =========================================================================
    const val ENABLE_INTERNET = true
    const val DOWNLOAD_ARTWORK = true
    const val INCLUDE_SYSTEM_AND_MESSAGING_AUDIO = false
    const val ONLINE_ENABLED = true
    const val ONLINE_DISCLAIMER_ACCEPTED = false
    const val ONLINE_QUALITY_WIFI = "high"
    const val ONLINE_QUALITY_MOBILE = "normal"
    const val ONLINE_CACHE_PLAYED = true
    const val ONLINE_CACHE_PLAYED_ON_MOBILE = true
    const val ONLINE_PRELOAD = true
    const val ONLINE_PRELOAD_ON_MOBILE = true
    const val ONLINE_CACHE_LIMIT_MB = 5120
    const val ONLINE_PREFER_LOCAL = true
    const val ONLINE_DOWNLOAD_QUALITY = "high"
    const val ONLINE_USE_ACCOUNT = true
    const val ONLINE_SEND_HISTORY_TO_YOUTUBE = true
    const val ONLINE_SEND_DISLIKES_TO_YOUTUBE = true

    const val SOURCE_QUALITY_WIFI = "lossless"
    const val SOURCE_QUALITY_MOBILE = "high"
    const val SOURCE_LOSSLESS_ONLY_ON_LOSSLESS_OUTPUTS = false
    const val SOURCE_SUBSTITUTE_YOUTUBE = true
    const val SOURCE_DOWNLOAD_QUALITY = "lossless"
    const val SOURCE_CACHE_LIMIT_MB = 2048
    const val SOURCE_UPGRADE_WHILE_PLAYING = false

    // =========================================================================
    // Animated Artwork Defaults
    // =========================================================================
    const val ANIMATED_ARTWORK_MODE = "always"
    const val ANIMATED_ARTWORK_SOURCE = "apple_then_youtube"
    const val ANIMATED_ARTWORK_IMMERSIVE_BACKGROUND = true
    const val ANIMATED_ARTWORK_ANIMATE_ALBUM_COVER = true
    const val ANIMATED_ARTWORK_AMBIENT_GLOW = false
    const val ANIMATED_ARTWORK_CACHE_LIMIT_MB = 300

    // =========================================================================
    // Account & Avatar Defaults
    // =========================================================================
    const val SELECTED_AVATAR_ASSET = "looper_mark.svg"
    const val WORDMARK_LOGO_ASSET = "logo_full.svg"
    const val ONLINE_LOGO_ASSET = "logo_full_music.svg"
    const val AVATAR_DYNAMIC_COLOR = false
    const val SHOW_HEADER_PROFILE_PHOTO = false

    fun createDefaultEqualizerGains(): List<Double> {
        val list = MutableList(48) { 0.0 }
        list[20] = -50.0 // Silence remove threshold dB
        list[22] = 0.2   // Crossfeed strength
        list[24] = -20.0 // Compressor threshold dB
        list[25] = 2.0   // Compressor ratio
        list[26] = 20.0  // Compressor attack ms
        list[27] = 250.0 // Compressor release ms
        list[29] = -24.0 // Loudnorm target
        list[31] = 2.5   // Stereo width factor
        list[34] = 1.0   // Pitch shift
        list[35] = 1.0   // Tempo shift
        list[39] = 150.0 // Speech highpass
        list[40] = 4000.0 // Speech lowpass
        list[44] = 1.0   // Tone shelving enabled
        list[45] = 1.0   // Pitch/tempo enabled
        return list
    }
}
