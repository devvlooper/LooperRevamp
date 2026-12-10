package com.looper.music.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.core.theme.AppColors
import com.looper.music.core.theme.AppCurves
import com.looper.music.core.theme.AppDurations
import com.looper.music.core.theme.AppFonts
import com.looper.music.core.theme.AppRadius
import com.looper.music.core.theme.AppSpacing
import com.looper.music.core.utils.Motion

/**
 * Shared "nothing here yet" layout (icon badge + bold uppercase title + dimmed subtitle,
 * optionally followed by an action), settling in with a fade and an 8.dp rise.
 */
@Composable
fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    @Suppress("UNUSED_PARAMETER") accentColor: Color? = null,
    action: (@Composable () -> Unit)? = null,
) {
    val reduced = Motion.reducedOf()
    var visible by remember { mutableStateOf(reduced) }
    LaunchedEffect(Unit) { visible = true }

    val t by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (reduced) 0 else AppDurations.medium1,
            easing = AppCurves.emphasized,
        ),
        label = "emptyStateEnter",
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.s24)
            .graphicsLayer {
                alpha = t
                translationY = if (reduced) 0f else 8.dp.toPx() * (1f - t)
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(AppRadius.md))
                .background(AppColors.Grey28)
                .padding(vertical = AppSpacing.s40, horizontal = AppSpacing.s24),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.06f))
                    .padding(AppSpacing.s24),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(48.dp),
                    tint = Color.White.copy(alpha = 0.70f),
                )
            }
            Spacer(modifier = Modifier.height(AppSpacing.s24))
            Text(
                text = title.uppercase(),
                textAlign = TextAlign.Center,
                fontFamily = AppFonts.family(AppFonts.JOST),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                letterSpacing = 2.sp,
            )
            if (subtitle != null) {
                Spacer(modifier = Modifier.height(AppSpacing.s12))
                Text(
                    text = subtitle,
                    textAlign = TextAlign.Center,
                    fontFamily = AppFonts.family(AppFonts.JOST),
                    fontSize = 13.sp,
                    color = Color.White.copy(alpha = 0.4f),
                    lineHeight = (13f * 1.5f).sp,
                )
            }
            if (action != null) {
                Spacer(modifier = Modifier.height(AppSpacing.s36))
                action()
            }
        }
    }
}
