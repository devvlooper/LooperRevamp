package com.looper.music.ui.welcome

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.looper.music.core.preferences.AppJsonStore
import com.looper.music.core.theme.AppColors
import com.looper.music.core.theme.AppCurves
import com.looper.music.core.theme.AppDurations
import com.looper.music.core.theme.AppRadius
import com.looper.music.platform.TouchHaptics
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class OnlineTasteProfile(
    val genres: List<String> = emptyList(),
    val artists: List<String> = emptyList(),
)

private val kBaseGenres = listOf(
    "Pop", "Hip-hop", "Rock", "Electronic", "R&B", "Indie", "Jazz",
    "Classical", "Metal", "Country", "Latin", "K-pop", "Bollywood", "Punjabi",
    "Lo-fi", "Reggae", "Blues", "Folk", "Soul", "Afrobeats", "EDM", "Devotional",
    "Acoustic", "Ambient", "Funk", "House", "Techno", "Punk", "Disco",
    "Synthwave", "Soundtracks", "Sufi", "Dance", "Alternative", "Hard Rock",
    "Classic Rock", "Indie Rock", "Indie Pop", "Trap", "Old School Hip-Hop",
    "Drill", "Deep House", "Dubstep", "Drum & Bass", "Trance", "Heavy Metal",
    "Nu-Metal", "Acoustic Pop", "Chill & Relax", "Workout", "Focus & Study",
    "Sleep", "Party", "80s Retro", "90s Hits", "2000s Nostalgia", "Ghazals",
    "Bhangra", "Telugu", "Tamil", "Kannada", "Malayalam", "Reggaeton",
    "Bachata", "Salsa", "Anime & J-Rock", "J-Pop", "C-Pop", "Gospel",
    "Piano & Instrumental", "Chillhop", "Post-Punk", "Grunge",
    "Progressive Rock", "Ska",
)

private val kSimilarGenres: Map<String, List<String>> = mapOf(
    "Pop" to listOf("Dance Pop", "Synthpop", "Indie Pop", "Electropop", "Teen Pop"),
    "Indie Rock" to listOf("Garage Rock", "Post-Punk Revival", "Math Rock", "Indie Pop"),
    "Hip-hop" to listOf("Trap", "Old School Hip-Hop", "Drill", "Boom Bap", "Conscious Rap"),
    "Electronic" to listOf("House", "Techno", "Dubstep", "Drum & Bass", "Trance", "Deep House"),
    "Jazz" to listOf("Smooth Jazz", "Bebop", "Fusion", "Vocal Jazz", "Bossa Nova"),
    "R&B" to listOf("Contemporary R&B", "Neo-Soul", "Quiet Storm", "Alternative R&B"),
    "Lo-fi" to listOf("Lo-fi Beats", "Chillhop", "Study Beats", "Sleep Lo-fi"),
    "Metal" to listOf("Heavy Metal", "Nu-Metal", "Death Metal", "Thrash Metal", "Power Metal"),
    "Afrobeats" to listOf("Amapiano", "Afro-pop", "Highlife"),
    "Bollywood" to listOf("Bollywood Romantic", "Bollywood Dance", "Retro Bollywood", "Sufi Bollywood", "Ghazals"),
)

private val kFeaturedArtists = listOf(
    "Taylor Swift", "The Weeknd", "Drake", "Eminem", "Billie Eilish",
    "Ed Sheeran", "Ariana Grande", "Coldplay", "Bruno Mars", "Dua Lipa",
    "Justin Bieber", "Post Malone", "Kendrick Lamar", "Imagine Dragons", "Queen",
    "BTS", "Bad Bunny", "Arijit Singh", "Diljit Dosanjh", "Shreya Ghoshal",
    "AP Dhillon", "Frank Ocean", "Tame Impala", "Radiohead", "Daft Punk",
    "Arctic Monkeys", "Fred again..", "SZA", "Tyler, The Creator", "Lana Del Rey",
    "Mac Miller", "Gorillaz", "Bon Iver", "AR Rahman", "Prateek Kuhad",
    "NewJeans", "Rosalía", "Burna Boy", "Khruangbin", "Mitski",
)

/**
 * Two-substep taste onboarding:
 * 1. Genres (75+ base genres with similar-genre expansion)
 * 2. Artists (animated reorder to top when selected)
 * Persisted to `AppJsonStore("online_taste")`.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TasteSetupScreen(
    jsonStore: AppJsonStore?,
    onBack: () -> Unit,
    onDone: () -> Unit,
    steps: Pair<String, String>? = null,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    var substep by remember { mutableIntStateOf(0) } // 0 = genres, 1 = artists
    var reverseSubstep by remember { mutableStateOf(false) }
    var genreQuery by remember { mutableStateOf("") }
    var artistQuery by remember { mutableStateOf("") }
    val selectedGenres = remember { mutableStateListOf<String>() }
    val selectedArtists = remember { mutableStateListOf<String>() }

    val expandedGenres = remember(selectedGenres.size) {
        val extras = selectedGenres.flatMap { kSimilarGenres[it].orEmpty() }
        (kBaseGenres + extras).distinct()
    }

    val shownGenres = remember(expandedGenres, genreQuery) {
        val q = genreQuery.trim().lowercase()
        if (q.isEmpty()) expandedGenres else expandedGenres.filter { it.lowercase().contains(q) }
    }

    val orderedArtists = remember(selectedArtists.size, artistQuery) {
        val selectedSet = selectedArtists.toSet()
        val all = selectedArtists.toList() + kFeaturedArtists.filterNot { it in selectedSet }
        val q = artistQuery.trim().lowercase()
        if (q.isEmpty()) all else all.filter { it.lowercase().contains(q) }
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
                        label = "Continue",
                        onBack = onBack,
                        onNext = {
                            reverseSubstep = false
                            substep = 1
                        },
                    )
                },
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = "Pick your genres",
                        style = setupTitleStyle(),
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Select a few genres to tune your home feed and mixes.",
                        style = setupBody(),
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                    Spacer(Modifier.height(16.dp))
                    Column(
                        modifier = Modifier
                            .weight(4f)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(AppRadius.xl))
                            .background(kSetupCard),
                    ) {
                        Box(
                            modifier = Modifier.padding(start = 15.dp, top = 15.dp, end = 15.dp),
                        ) {
                            TasteSearchField(
                                value = genreQuery,
                                onValueChange = { genreQuery = it },
                                hint = "Search genres",
                            )
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .fadeBottomEdge(),
                        ) {
                            FlowRow(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .padding(horizontal = 15.dp, vertical = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                shownGenres.forEach { genre ->
                                    val picked = genre in selectedGenres
                                    val bg by animateColorAsState(
                                        targetValue = if (picked) kSetupInner else kSetupInner.copy(alpha = 0f),
                                        animationSpec = tween(AppDurations.short4, easing = AppCurves.standard),
                                        label = "genreBg",
                                    )
                                    val borderColor = if (picked) AppColors.Grey2A else kSetupLine
                                    SetupPressable(
                                        onClick = {
                                            TouchHaptics.selection(view)
                                            if (picked) selectedGenres.remove(genre)
                                            else selectedGenres.add(genre)
                                        },
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .height(39.dp)
                                                .clip(RoundedCornerShape(8.5.dp))
                                                .background(bg)
                                                .border(1.dp, borderColor, RoundedCornerShape(8.5.dp))
                                                .padding(horizontal = 14.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            if (picked) {
                                                SetupCheck(checked = true, size = 16.dp)
                                                Spacer(Modifier.width(8.dp))
                                            }
                                            Text(
                                                text = genre,
                                                style = setupBody(size = 15f, color = Color.White),
                                            )
                                        }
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
                title = "Pick favorite artists",
                description = "Selected artists float to the top. You can change this anytime.",
                expand = true,
                bottom = {
                    SetupBottomBar(
                        label = "Almost there",
                        onBack = {
                            reverseSubstep = true
                            substep = 0
                        },
                        onNext = {
                            scope.launch {
                                val profile = OnlineTasteProfile(
                                    genres = selectedGenres.toList(),
                                    artists = selectedArtists.toList(),
                                )
                                jsonStore?.putString(
                                    "online_taste",
                                    Json.encodeToString(profile),
                                )
                                onDone()
                            }
                        },
                    )
                },
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(AppRadius.xl))
                        .background(AppColors.Grey14)
                        .padding(start = 15.dp, top = 15.dp, end = 15.dp),
                ) {
                    TasteSearchField(
                        value = artistQuery,
                        onValueChange = { artistQuery = it },
                        hint = "Search artists",
                    )
                    Spacer(Modifier.height(16.dp))
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .fadeBottomEdge(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        contentPadding = PaddingValues(bottom = 40.dp),
                    ) {
                        items(orderedArtists, key = { it }) { artist ->
                            val picked = artist in selectedArtists
                            ArtistTile(
                                name = artist,
                                picked = picked,
                                onClick = {
                                    TouchHaptics.selection(view)
                                    if (picked) selectedArtists.remove(artist)
                                    else selectedArtists.add(artist)
                                },
                                modifier = Modifier.animateItem(),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TasteSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    hint: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.5.dp))
            .border(1.dp, AppColors.Grey2A, RoundedCornerShape(8.5.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp),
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
                modifier = Modifier.fillMaxWidth(),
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

@Composable
private fun ArtistTile(
    name: String,
    picked: Boolean,
    onClick: () -> Unit,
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

    SetupPressable(
        onClick = onClick,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(101f / 116f)
                .clip(RoundedCornerShape(8.5.dp))
                .background(bg)
                .border(1.dp, borderColor, RoundedCornerShape(8.5.dp))
                .padding(start = 6.dp, top = 14.dp, end = 6.dp, bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .width(66.dp)
                    .height(60.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .clip(CircleShape)
                        .background(AppColors.Grey26),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Person,
                        contentDescription = null,
                        tint = AppColors.Grey80,
                        modifier = Modifier.size(28.dp),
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
