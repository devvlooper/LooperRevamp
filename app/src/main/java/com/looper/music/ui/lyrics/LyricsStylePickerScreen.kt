package com.looper.music.ui.lyrics

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.core.defaults.LyricsStyle
import com.looper.music.core.theme.AppColors
import com.looper.music.core.theme.AppFonts

/**
 * Interactive live preview carousel for all 12 [LyricsStyle]s.
 */
@Composable
fun LyricsStylePickerScreen(
    selectedStyle: LyricsStyle,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    onSelectStyle: (LyricsStyle) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val playfair = AppFonts.loadFontFamily(context.assets, "Playfair Display")
    val jetbrains = AppFonts.loadFontFamily(context.assets, "JetBrains Mono")
    val spaceGrotesk = AppFonts.loadFontFamily(context.assets, "Space Grotesk")

    Surface(
        modifier = modifier.fillMaxSize(),
        color = Color(0xFF0A0A0C),
        contentColor = Color.White,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(vertical = 12.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White)
                }
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Lyrics Style",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                    Text(
                        text = "12 live styles • Portrait & Landscape",
                        fontSize = 12.sp,
                        color = Color.White.copy(alpha = 0.6f),
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            LazyRow(
                contentPadding = PaddingValues(horizontal = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.weight(1f),
            ) {
                items(LyricsStyle.entries, key = { it.id }) { style ->
                    val isSelected = style == selectedStyle
                    val fontFamily = style.accentFontFamily(playfair, jetbrains, spaceGrotesk, null)
                    val bgBrush = when (style) {
                        LyricsStyle.Oled -> Brush.verticalGradient(listOf(Color.Black, Color.Black))
                        LyricsStyle.Editorial -> Brush.verticalGradient(listOf(AppColors.Warm0F, Color(0xFF1A1612)))
                        LyricsStyle.Vinyl -> Brush.verticalGradient(listOf(Color(0xFF241A14), Color(0xFF090706)))
                        LyricsStyle.Timeline -> Brush.verticalGradient(listOf(AppColors.Grey08, Color(0xFF14161A)))
                        else -> Brush.verticalGradient(listOf(accentColor.copy(alpha = 0.35f), Color(0xFF0E0E12)))
                    }

                    Box(
                        modifier = Modifier
                            .width(220.dp)
                            .height(380.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .background(bgBrush)
                            .border(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) accentColor else Color.White.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(24.dp),
                            )
                            .clickable { onSelectStyle(style) }
                            .padding(20.dp),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = style.label,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                )
                                if (isSelected) {
                                    Box(
                                        modifier = Modifier
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(accentColor),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            Icons.Rounded.Check,
                                            contentDescription = "Selected",
                                            tint = Color.Black,
                                            modifier = Modifier.size(14.dp),
                                        )
                                    }
                                }
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = "Dancing in the",
                                    fontSize = 15.sp,
                                    color = Color.White.copy(alpha = 0.4f),
                                    fontFamily = fontFamily,
                                    textAlign = style.defaultAlignment(),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Text(
                                    text = "neon afterglow",
                                    fontSize = (style.baseFontSizeSp() * 0.85f).sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (style.forcesActiveColor) accentColor else Color.White,
                                    fontFamily = fontFamily,
                                    textAlign = style.defaultAlignment(),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Text(
                                    text = "holding onto sound",
                                    fontSize = 15.sp,
                                    color = Color.White.copy(alpha = 0.4f),
                                    fontFamily = fontFamily,
                                    textAlign = style.defaultAlignment(),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }

                            Text(
                                text = if (style.isSideLandscape) "Side-by-side landscape" else "Full-width landscape",
                                fontSize = 11.sp,
                                color = Color.White.copy(alpha = 0.55f),
                            )
                        }
                    }
                }
            }
        }
    }
}
