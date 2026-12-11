package com.looper.music.ui.lyrics

import com.looper.music.ui.lyrics.editor.LyricsEditorSheet

import android.content.res.Configuration
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.core.defaults.LyricsStyle
import com.looper.music.core.theme.AppColors
import com.looper.music.core.theme.AppFonts
import com.looper.music.playback.PlaybackUiState
import com.looper.music.ui.shaders.AmbientFluidBackground
import kotlinx.coroutines.launch

/**
 * 1:1 port of `LyricsSyncMode` (`lib/features/playback/presentation/screens/lyrics_view.dart`).
 */
enum class LyricsSyncMode {
    Synced,
    Plain,
}

/**
 * 1:1 port of `LyricsView` (`lib/features/playback/presentation/screens/lyrics_view.dart`).
 */
@Composable
fun LyricsView(
    style: LyricsStyle,
    playbackState: PlaybackUiState,
    tertiaryColor: Color,
    initialFontScale: Float = 1f,
    initialSyncStyle: String = "word",
    inactiveOpacity: Float = 0.35f,
    disableBlur: Boolean = false,
    userFontName: String? = null,
    onSelectStyle: (LyricsStyle) -> Unit = {},
    onDismiss: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Long) -> Unit,
    onOffsetChange: (Long) -> Unit = {},
    onSaveRawLrc: (String) -> Unit = {},
    onAuditionProvider: (String) -> Unit = {},
    onClearWrong: () -> Unit = {},
) {
    AndroidLyricsScreen(
        style = style,
        playbackState = playbackState,
        tertiaryColor = tertiaryColor,
        initialFontScale = initialFontScale,
        initialSyncStyle = initialSyncStyle,
        inactiveOpacity = inactiveOpacity,
        disableBlur = disableBlur,
        userFontName = userFontName,
        onSelectStyle = onSelectStyle,
        onDismiss = onDismiss,
        onPlayPause = onPlayPause,
        onNext = onNext,
        onPrevious = onPrevious,
        onSeek = onSeek,
        onOffsetChange = onOffsetChange,
        onSaveRawLrc = onSaveRawLrc,
        onAuditionProvider = onAuditionProvider,
        onClearWrong = onClearWrong,
    )
}

/**
 * Full-featured Portrait & Landscape Lyrics Screen supporting all 12 [LyricsStyle]s,
 * 60fps word/char sync, [LyricsFollowMotion], plain/unsynced rendering, in-lyrics search,
 * multi-line selection/share PNG card, [LyricsMenuSheet], and [LyricsEditorSheet].
 */
@Composable
fun AndroidLyricsScreen(
    style: LyricsStyle,
    playbackState: PlaybackUiState,
    tertiaryColor: Color,
    initialFontScale: Float = 1f,
    initialSyncStyle: String = "word",
    inactiveOpacity: Float = 0.35f,
    disableBlur: Boolean = false,
    userFontName: String? = null,
    onSelectStyle: (LyricsStyle) -> Unit = {},
    onDismiss: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Long) -> Unit,
    onOffsetChange: (Long) -> Unit = {},
    onSaveRawLrc: (String) -> Unit = {},
    onAuditionProvider: (String) -> Unit = {},
    onClearWrong: () -> Unit = {},
) {
    val song = playbackState.currentSong ?: return
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val accent = MaterialTheme.colorScheme.primary
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    val stateHolder = rememberLyricsStateHolder()
    LaunchedEffect(playbackState.lyrics, playbackState.activeLyricIndex) {
        stateHolder.updateFromPlaybackLines(playbackState.lyrics, playbackState.activeLyricIndex)
    }
    val uiState = stateHolder.state

    var fontScale by remember(initialFontScale) { mutableFloatStateOf(initialFontScale) }
    var syncStyle by remember(initialSyncStyle) { mutableStateOf(initialSyncStyle) }
    var showMenu by remember { mutableStateOf(false) }
    var showStylePicker by remember { mutableStateOf(false) }
    var showShareSheet by remember { mutableStateOf(false) }
    var showEditor by remember { mutableStateOf(false) }
    var showGestures by remember { mutableStateOf(false) }

    val playfair = remember { AppFonts.loadFontFamily(context.assets, "Playfair Display") }
    val jetbrains = remember { AppFonts.loadFontFamily(context.assets, "JetBrains Mono") }
    val spaceGrotesk = remember { AppFonts.loadFontFamily(context.assets, "Space Grotesk") }
    val userFont = remember(userFontName) {
        userFontName?.let { AppFonts.loadFontFamily(context.assets, it) }
    }
    val effectiveFont = style.accentFontFamily(playfair, jetbrains, spaceGrotesk, userFont)

    val displayPosMs = rememberInterpolatedPositionMs(
        positionMs = playbackState.positionMs + uiState.offsetMs,
        isPlaying = playbackState.isPlaying,
    )

    val listState = rememberLazyListState()
    val followMotion = rememberLyricsFollowMotion(
        listState = listState,
        activeIndex = uiState.activeIndex,
        isSynced = uiState.isSynced,
    )

    val activeColor = when (style) {
        LyricsStyle.Vinyl -> AppColors.Sand
        LyricsStyle.Oled -> Color.White
        else -> if (style.forcesActiveColor) accent else Color.White
    }
    val inactiveColor = when (style) {
        LyricsStyle.Vinyl -> AppColors.Sand.copy(alpha = 0.45f)
        else -> Color.White.copy(alpha = 0.72f)
    }
    val effectiveInactiveOpacity = if (style == LyricsStyle.Oled) 0.18f else inactiveOpacity
    val fontSize = (style.baseFontSizeSp(isLandscape) * fontScale).coerceIn(14f, 54f).sp
    val fontWeight = style.baseFontWeight()
    val alignment = style.defaultAlignment()

    Box(modifier = Modifier.fillMaxSize()) {
        // Style background
        when (style) {
            LyricsStyle.Oled -> Box(Modifier.fillMaxSize().background(Color.Black))
            LyricsStyle.Editorial -> Box(Modifier.fillMaxSize().background(AppColors.Warm0F))
            LyricsStyle.Timeline -> TimelineGridBackground(modifier = Modifier.fillMaxSize())
            LyricsStyle.Vinyl -> Box(
                Modifier.fillMaxSize().background(
                    Brush.radialGradient(listOf(Color(0xFF241A14), Color(0xFF0D0A08), AppColors.Black05)),
                ),
            )
            LyricsStyle.Karaoke -> KaraokeSpotlightBackground(accentColor = accent, modifier = Modifier.fillMaxSize())
            LyricsStyle.M3 -> Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        listOf(
                            androidx.compose.ui.graphics.lerp(AppColors.Grey0D, accent, 0.10f),
                            AppColors.Grey0A,
                        ),
                    ),
                ),
            )
            LyricsStyle.Zen -> ZenBreathingBackground(accentColor = accent, modifier = Modifier.fillMaxSize())
            LyricsStyle.BigType -> Box(
                Modifier.fillMaxSize().background(
                    androidx.compose.ui.graphics.lerp(AppColors.Grey08, accent, 0.10f),
                ),
            )
            LyricsStyle.Poster -> PosterCoverBackdrop(artworkPath = song.artworkPath)
            else -> AmbientFluidBackground(
                primaryColor = accent,
                secondaryColor = tertiaryColor,
                modifier = Modifier.fillMaxSize(),
            )
        }

        val lyricsListContent: @Composable (Modifier) -> Unit = { listModifier ->
            Box(modifier = listModifier) {
                if (uiState.isLoading) {
                    LyricsSkeleton(fontScale = fontScale)
                } else if (uiState.lines.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = "No lyrics found for this track",
                            color = Color.White.copy(alpha = 0.65f),
                            fontSize = 15.sp,
                        )
                    }
                } else {
                    Row(modifier = Modifier.fillMaxSize()) {
                        if (style == LyricsStyle.Timeline) {
                            TimelineRail(
                                accentColor = accent,
                                modifier = Modifier.padding(start = 18.dp, top = 24.dp, bottom = 24.dp),
                            )
                        }
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 32.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            itemsIndexed(uiState.lines) { index, line ->
                                AdvancedLyricRenderer(
                                    line = line,
                                    index = index,
                                    activeIndex = uiState.activeIndex,
                                    currentPositionMs = displayPosMs,
                                    isSynced = uiState.isSynced,
                                    syncStyle = syncStyle,
                                    activeColor = activeColor,
                                    inactiveColor = inactiveColor,
                                    inactiveOpacity = effectiveInactiveOpacity,
                                    disableBlur = disableBlur,
                                    fontSize = fontSize,
                                    fontWeight = fontWeight,
                                    fontFamily = effectiveFont,
                                    fontStyle = FontStyle.Normal,
                                    fontScale = fontScale,
                                    baseAlignment = alignment,
                                    showTranslation = uiState.showTranslation,
                                    showRomanization = uiState.showRomanization,
                                    isSelectionMode = uiState.isSelectionMode,
                                    isSelected = index in uiState.selectedIndices,
                                    isSearchMatch = index in uiState.matchingIndices,
                                    onTap = {
                                        if (uiState.isSelectionMode) {
                                            stateHolder.toggleLineSelection(index)
                                        } else if (uiState.isSynced) {
                                            followMotion.resumeSync()
                                            onSeek(line.startMs)
                                        }
                                    },
                                    onLongPress = {
                                        stateHolder.enterSelectionMode(index)
                                    },
                                )
                            }
                        }
                    }
                }

                ResumeSyncPill(
                    visible = followMotion.isBrowsing && uiState.isSynced && !uiState.isSelectionMode,
                    accentColor = accent,
                    onResume = {
                        followMotion.resumeSync()
                        if (uiState.activeIndex >= 0) {
                            scope.launch { listState.animateScrollToItem(uiState.activeIndex) }
                        }
                    },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 16.dp),
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
        ) {
            LyricsTopChrome(
                style = style,
                title = song.title,
                artist = song.artist ?: "Unknown Artist",
                artworkPath = song.artworkPath,
                onDismiss = onDismiss,
                onToggleSearch = { stateHolder.toggleSearch() },
                onOpenMenu = { showMenu = true },
            )

            AnimatedVisibility(visible = uiState.isSearchOpen) {
                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = { q ->
                        stateHolder.setSearchQuery(q)
                        val firstMatch = stateHolder.state.matchingIndices.firstOrNull()
                        if (firstMatch != null) {
                            followMotion.pauseForBrowsing()
                            scope.launch { listState.animateScrollToItem(firstMatch) }
                        }
                    },
                    placeholder = { Text("Search lyrics...", color = Color.White.copy(alpha = 0.5f)) },
                    singleLine = true,
                    trailingIcon = {
                        IconButton(onClick = { stateHolder.toggleSearch() }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close search", tint = Color.White)
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = accent,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.25f),
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 6.dp),
                )
            }

            if (isLandscape) {
                val layout = style.landscapeLayout()
                Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    if (layout == LyricsLandscapeLayout.LEFT_CONTROLS) {
                        Column(
                            modifier = Modifier
                                .weight(0.38f)
                                .fillMaxHeight()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            if (style == LyricsStyle.Vinyl) {
                                VinylDiscSpinner(song.artworkPath, playbackState.isPlaying)
                                Spacer(Modifier.height(12.dp))
                            }
                            LyricsBottomChrome(
                                style = style,
                                artworkPath = song.artworkPath,
                                title = song.title,
                                artist = song.artist ?: "Unknown Artist",
                                isPlaying = playbackState.isPlaying,
                                positionMs = playbackState.positionMs,
                                durationMs = playbackState.durationMs,
                                accentColor = accent,
                                onPlayPause = onPlayPause,
                                onPrevious = onPrevious,
                                onNext = onNext,
                                onSeek = onSeek,
                            )
                        }
                    }

                    lyricsListContent(Modifier.weight(1f).fillMaxHeight())

                    if (layout == LyricsLandscapeLayout.RIGHT_CONTROLS) {
                        Column(
                            modifier = Modifier
                                .weight(0.38f)
                                .fillMaxHeight()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            LyricsBottomChrome(
                                style = style,
                                artworkPath = song.artworkPath,
                                title = song.title,
                                artist = song.artist ?: "Unknown Artist",
                                isPlaying = playbackState.isPlaying,
                                positionMs = playbackState.positionMs,
                                durationMs = playbackState.durationMs,
                                accentColor = accent,
                                onPlayPause = onPlayPause,
                                onPrevious = onPrevious,
                                onNext = onNext,
                                onSeek = onSeek,
                            )
                        }
                    }
                }
            } else {
                if (style == LyricsStyle.Editorial) {
                    EditorialMasthead(title = song.title, artist = song.artist ?: "Unknown Artist", playfair = playfair)
                } else if (style == LyricsStyle.Vinyl) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        VinylDiscSpinner(artworkPath = song.artworkPath, isPlaying = playbackState.isPlaying)
                    }
                }

                lyricsListContent(Modifier.weight(1f).fillMaxWidth())

                if (uiState.isSelectionMode) {
                    LyricsSelectionToolbar(
                        visible = true,
                        selectedCount = uiState.selectedIndices.size,
                        accentColor = accent,
                        onCopy = {
                            clipboard.setText(AnnotatedString(uiState.selectedText))
                            Toast.makeText(context, "Copied lyrics", Toast.LENGTH_SHORT).show()
                            stateHolder.clearSelection()
                        },
                        onSelectConsecutive = { stateHolder.selectConsecutiveRange() },
                        onShareCard = { showShareSheet = true },
                        onClear = { stateHolder.clearSelection() },
                    )
                } else {
                    LyricsBottomChrome(
                        style = style,
                        artworkPath = song.artworkPath,
                        title = song.title,
                        artist = song.artist ?: "Unknown Artist",
                        isPlaying = playbackState.isPlaying,
                        positionMs = playbackState.positionMs,
                        durationMs = playbackState.durationMs,
                        accentColor = accent,
                        onPlayPause = onPlayPause,
                        onPrevious = onPrevious,
                        onNext = onNext,
                        onSeek = onSeek,
                    )
                }
            }
        }

        if (showStylePicker) {
            LyricsStylePickerScreen(
                selectedStyle = style,
                accentColor = accent,
                onSelectStyle = {
                    onSelectStyle(it)
                    showStylePicker = false
                },
                onDismiss = { showStylePicker = false },
            )
        }
    }

    if (showMenu) {
        LyricsMenuSheet(
            fontScale = fontScale,
            syncStyle = syncStyle,
            showTranslation = uiState.showTranslation,
            showRomanization = uiState.showRomanization,
            activeProvider = uiState.activeProvider,
            accentColor = accent,
            onScaleChange = { fontScale = it },
            onSyncStyleChange = { syncStyle = it },
            onToggleTranslation = { stateHolder.toggleTranslation() },
            onToggleRomanization = { stateHolder.toggleRomanization() },
            onOpenStylePicker = { showStylePicker = true },
            onOpenSearch = { stateHolder.toggleSearch() },
            onSelectLines = { stateHolder.enterSelectionMode() },
            onOpenEditor = { showEditor = true },
            onAuditionProvider = onAuditionProvider,
            onClearWrong = {
                stateHolder.clearWrong()
                onClearWrong()
            },
            onOpenGesturesTutorial = { showGestures = true },
            onDismiss = { showMenu = false },
        )
    }

    if (showShareSheet) {
        LyricsShareSheet(
            lines = uiState.selectedLines.map { it.text },
            title = song.title,
            artist = song.artist ?: "Unknown Artist",
            artworkPath = song.artworkPath,
            accentColor = accent,
            onDismiss = { showShareSheet = false },
        )
    }

    if (showEditor) {
        LyricsEditorSheet(
            title = song.title,
            lines = uiState.lines,
            currentOffsetMs = uiState.offsetMs,
            currentPositionMs = playbackState.positionMs,
            accentColor = accent,
            onOffsetChange = {
                stateHolder.setOffsetMs(it)
                onOffsetChange(it)
            },
            onSaveRawLrc = onSaveRawLrc,
            onDismiss = { showEditor = false },
        )
    }

    if (showGestures) {
        LyricsGesturesTutorialSheet(
            accentColor = accent,
            onDismiss = { showGestures = false },
        )
    }
}
