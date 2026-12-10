package com.looper.music.ui.components

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.core.theme.AppFonts
import com.looper.music.core.theme.AppRadius
import com.looper.music.core.theme.AppSpacing

object MochyColors {
    val secondary = Color(0xFF9A9AA0)
}

@Composable
fun MochyCardRow(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    onTap: (() -> Unit)? = null,
    margin: PaddingValues = PaddingValues(0.dp),
) {
    val accent = MaterialTheme.colorScheme.primary
    val radius = RoundedCornerShape(AppRadius.xxl)
    Box(modifier = modifier.padding(margin)) {
        PremiumSection(
            borderRadius = radius,
            forceNoBlur = true,
            useCenter = false,
            onTap = onTap,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = AppSpacing.s14,
                        top = AppSpacing.s12,
                        end = AppSpacing.s16,
                        bottom = AppSpacing.s12,
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(19.dp),
                        tint = accent,
                    )
                }
                Spacer(modifier = Modifier.width(AppSpacing.s14))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontFamily = AppFonts.family(AppFonts.JOST),
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.48).sp,
                    )
                    if (subtitle != null) {
                        Spacer(modifier = Modifier.height(AppSpacing.s2))
                        Text(
                            text = subtitle,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            fontFamily = AppFonts.family(AppFonts.JOST),
                            color = MochyColors.secondary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = (-0.25).sp,
                            lineHeight = (12.5f * 1.3f).sp,
                        )
                    }
                }
                if (trailing != null) {
                    Spacer(modifier = Modifier.width(AppSpacing.s10))
                    trailing()
                }
            }
        }
    }
}
