package com.looper.music.ui.sheets

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.core.theme.AppColors
import com.looper.music.core.theme.AppFonts
import com.looper.music.core.theme.AppRadius
import com.looper.music.core.theme.AppSpacing

data class SortOption(
    val id: String,
    val label: String,
)

typealias SortMenuItem = SortOption

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SortMenuSheet(
    title: String = "Sort By",
    options: List<SortOption>,
    selectedOptionId: String,
    ascending: Boolean,
    onSelectOption: (String) -> Unit,
    onToggleAscending: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val assets = LocalContext.current.assets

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
                    text = title,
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = if (ascending) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
                        contentDescription = if (ascending) "Ascending" else "Descending",
                        tint = AppColors.textSub,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = if (ascending) "Asc" else "Desc",
                        style = AppFonts.familyStyle(
                            assets = assets,
                            familyName = AppFonts.STACK_SANS_TEXT,
                            weightDelta = 0,
                            color = AppColors.textSub,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 0.sp,
                        ),
                    )
                    Switch(checked = ascending, onCheckedChange = onToggleAscending)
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
                options.forEach { option ->
                    val selected = option.id == selectedOptionId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .clip(RoundedCornerShape(AppRadius.ml))
                            .background(Color.White.copy(alpha = if (selected) 0.10f else 0.05f))
                            .clickable {
                                onSelectOption(option.id)
                                onDismiss()
                            },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Spacer(Modifier.width(AppSpacing.s20))
                        Text(
                            text = option.label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = AppFonts.familyStyle(
                                assets = assets,
                                familyName = AppFonts.STACK_SANS_TEXT,
                                weightDelta = 0,
                                color = Color.White.copy(alpha = if (selected) 1f else 0.8f),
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
                            Spacer(Modifier.width(AppSpacing.s20))
                        } else {
                            Spacer(Modifier.width(AppSpacing.s20))
                        }
                    }
                }
            }
        }
    }
}
