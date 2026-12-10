package com.looper.music.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.R
import com.looper.music.core.theme.AppCurves
import com.looper.music.core.theme.AppDurations
import com.looper.music.core.theme.AppFonts
import com.looper.music.core.theme.AppRadius
import com.looper.music.core.theme.AppSpacing
import com.looper.music.core.utils.Motion

/**
 * Pill shown while Pass 2 metadata/artwork enrichment is running (`enrichment_indicator.dart`):
 * - [LooperLoader] (13.dp) + rolling [pendingCount] text (`R.string.enrichingSongs`)
 * - 1.5.dp bottom progress hairline (`done / maxSeenPending`)
 */
@Composable
fun EnrichmentIndicator(
    pendingCount: Int,
    modifier: Modifier = Modifier,
) {
    var runTotal by remember { mutableIntStateOf(0) }
    if (pendingCount <= 0) {
        runTotal = 0
    } else if (pendingCount > runTotal) {
        runTotal = pendingCount
    }
    val progress = if (runTotal <= 0) 0f else (1f - pendingCount.toFloat() / runTotal.toFloat()).coerceIn(0f, 1f)
    val reduced = Motion.reducedOf()

    AnimatedContent(
        targetState = pendingCount > 0,
        transitionSpec = {
            val enter = if (reduced) {
                fadeIn(tween(AppDurations.medium2, easing = AppCurves.standard))
            } else {
                fadeIn(tween(AppDurations.medium2, easing = AppCurves.standard)) +
                    scaleIn(initialScale = 0.92f, animationSpec = tween(AppDurations.medium2, easing = AppCurves.standard))
            }
            enter togetherWith fadeOut(tween(AppDurations.medium2, easing = AppCurves.exit))
        },
        label = "enrichmentPillSwap",
        modifier = modifier,
    ) { active ->
        if (!active) {
            Spacer(Modifier)
        } else {
            EnrichmentPill(pending = pendingCount, progress = progress)
        }
    }
}

@Composable
fun EnrichmentIndicator(
    isActive: Boolean,
    processed: Int,
    total: Int,
    @Suppress("UNUSED_PARAMETER") label: String = "",
    modifier: Modifier = Modifier,
) {
    val remaining = if (isActive && total > 0) (total - processed).coerceAtLeast(1) else 0
    EnrichmentIndicator(pendingCount = remaining, modifier = modifier)
}

@Composable
private fun EnrichmentPill(
    pending: Int,
    progress: Float,
) {
    val accent = MaterialTheme.colorScheme.primary
    val assets = LocalContext.current.assets
    val animatedProgress by animateFloatAsState(
        targetValue = progress,
        animationSpec = tween(durationMillis = AppDurations.medium4, easing = AppCurves.standard),
        label = "enrichmentProgress",
    )
    val shape = RoundedCornerShape(AppRadius.x5l)

    Box(
        modifier = Modifier
            .width(IntrinsicSize.Max)
            .shadow(
                elevation = 8.dp,
                shape = shape,
                ambientColor = accent.copy(alpha = 0.12f),
                spotColor = accent.copy(alpha = 0.12f),
            )
            .clip(shape)
            .background(Color(0xFF0E0E10).copy(alpha = 0.88f))
            .border(1.dp, accent.copy(alpha = 0.22f), shape),
    ) {
        Row(
            modifier = Modifier.padding(
                start = AppSpacing.s10,
                top = AppSpacing.s7,
                end = AppSpacing.s13,
                bottom = AppSpacing.s8,
            ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LooperLoader(size = 13.dp, color = accent)
            Spacer(Modifier.width(AppSpacing.s8))
            AnimatedContent(
                targetState = pending,
                transitionSpec = {
                    (slideInVertically(tween(AppDurations.medium1)) { (it * 0.6f).toInt() } +
                        fadeIn(tween(AppDurations.medium1))) togetherWith
                        (slideOutVertically(tween(AppDurations.medium1)) { -(it * 0.6f).toInt() } +
                            fadeOut(tween(AppDurations.medium1)))
                },
                label = "enrichmentCountRoll",
            ) { count ->
                Text(
                    text = stringResource(R.string.enrichingSongs, count),
                    style = AppFonts.familyStyle(
                        assets = assets,
                        familyName = AppFonts.JOST,
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.2.sp,
                    ),
                    maxLines = 1,
                )
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(start = 14.dp, end = 14.dp, bottom = 2.dp)
                .height(1.5.dp)
                .clip(RoundedCornerShape(1.dp))
                .background(Color.White.copy(alpha = 0.06f)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(animatedProgress)
                    .background(accent),
            )
        }
    }
}
