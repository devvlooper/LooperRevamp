package com.looper.music.ui.screens.songs

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.R
import com.looper.music.core.defaults.LibrarySortOption
import com.looper.music.core.theme.AppColors
import com.looper.music.core.theme.AppFonts
import com.looper.music.core.theme.AppRadius
import com.looper.music.core.theme.AppSpacing
import com.looper.music.platform.TouchHaptics
import com.looper.music.ui.sheets.AppBottomSheet

/**
 * The library's song sort menu matching `lib/features/library/presentation/widgets/songs/sort_bottom_sheet.dart`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SortBottomSheet(
    selectedStrategy: LibrarySortOption,
    isAscending: Boolean,
    onSelectStrategy: (LibrarySortOption) -> Unit,
    onToggleSortOrder: () -> Unit,
    onDismiss: () -> Unit,
) {
    val view = LocalView.current
    val assets = LocalContext.current.assets

    val items: List<Triple<String, ImageVector, LibrarySortOption>> = listOf(
        Triple(stringResource(R.string.dateAdded), Icons.Rounded.CalendarToday, LibrarySortOption.DateAdded),
        Triple(stringResource(R.string.title), Icons.Rounded.Title, LibrarySortOption.Title),
        Triple(stringResource(R.string.artist), Icons.Rounded.Mic, LibrarySortOption.Artist),
        Triple(stringResource(R.string.album), Icons.Rounded.Album, LibrarySortOption.Album),
        Triple(stringResource(R.string.duration), Icons.Rounded.Schedule, LibrarySortOption.Duration),
        Triple(stringResource(R.string.year), Icons.Rounded.DateRange, LibrarySortOption.Year),
        Triple(stringResource(R.string.mostPlayed), Icons.Rounded.TrendingUp, LibrarySortOption.PlayCount),
        Triple(stringResource(R.string.recentlyPlayed), Icons.Rounded.History, LibrarySortOption.LastPlayed),
        Triple(stringResource(R.string.mostFullyPlayed), Icons.Rounded.CheckCircleOutline, LibrarySortOption.FullPlays),
    )

    AppBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = AppColors.Grey08,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = AppSpacing.s22,
                        top = AppSpacing.s6,
                        end = AppSpacing.s22,
                        bottom = AppSpacing.s20,
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.sortOrder),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = AppFonts.familyStyle(
                        assets = assets,
                        familyName = AppFonts.SPACE_GROTESK,
                        weightDelta = 0,
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 23.sp,
                        letterSpacing = (-0.36).sp,
                    ),
                    modifier = Modifier.weight(1f),
                )

                TextButton(
                    onClick = {
                        TouchHaptics.light(view)
                        onToggleSortOrder()
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = Color.White,
                        containerColor = Color.White.copy(alpha = 0.05f),
                    ),
                    shape = RoundedCornerShape(AppRadius.ml),
                    contentPadding = PaddingValues(
                        horizontal = AppSpacing.s14,
                        vertical = AppSpacing.s8,
                    ),
                ) {
                    Icon(
                        imageVector = if (isAscending) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(AppSpacing.s6))
                    Text(
                        text = stringResource(if (isAscending) R.string.ascending else R.string.descending),
                        style = AppFonts.familyStyle(
                            assets = assets,
                            familyName = AppFonts.STACK_SANS_TEXT,
                            weightDelta = 0,
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 0.sp,
                        ),
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.s30)
                    .height(1.dp)
                    .background(Color.White.copy(alpha = 0.02f)),
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(
                        start = AppSpacing.s22,
                        top = AppSpacing.s16,
                        end = AppSpacing.s22,
                        bottom = 37.dp,
                    ),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.s8),
            ) {
                items.forEach { (label, icon, strategy) ->
                    val selected = selectedStrategy == strategy
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .clip(RoundedCornerShape(AppRadius.ml))
                            .background(Color.White.copy(alpha = if (selected) 0.10f else 0.05f))
                            .clickable {
                                TouchHaptics.light(view)
                                onSelectStrategy(strategy)
                            },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Spacer(Modifier.width(AppSpacing.s18))
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = if (selected) 1f else 0.72f),
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(AppSpacing.s14))
                        Text(
                            text = label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = AppFonts.familyStyle(
                                assets = assets,
                                familyName = AppFonts.STACK_SANS_TEXT,
                                weightDelta = 0,
                                color = Color.White.copy(alpha = if (selected) 1f else 0.80f),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                letterSpacing = (-0.28).sp,
                            ),
                            modifier = Modifier.weight(1f),
                        )
                        if (selected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        Spacer(Modifier.width(AppSpacing.s20))
                    }
                }
            }
        }
    }
}
