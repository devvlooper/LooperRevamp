package com.looper.music.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.looper.music.core.theme.AppRadius
import com.looper.music.core.theme.AppSpacing

/**
 * 1:1 port of `library_skeletons.dart`.
 */
@Composable
fun HomeHeaderSkeleton(modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth().padding(horizontal = AppSpacing.s20)) {
        Box(modifier = Modifier.width(64.dp).height(16.dp).clip(RoundedCornerShape(AppRadius.xs)).skeletonBone())
        Spacer(Modifier.height(AppSpacing.s6))
        Box(modifier = Modifier.width(140.dp).height(32.dp).clip(RoundedCornerShape(AppRadius.sm)).skeletonBone())
    }
}

@Composable
fun OnlineMoodChipsSkeleton(modifier: Modifier = Modifier) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = AppSpacing.s20),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.s8),
        modifier = modifier.fillMaxWidth(),
    ) {
        items(6) {
            Box(modifier = Modifier.width(88.dp).height(36.dp).clip(RoundedCornerShape(AppRadius.full)).skeletonBone())
        }
    }
}

@Composable
fun OnlineCardSkeleton(modifier: Modifier = Modifier) {
    Column(modifier = modifier.width(140.dp)) {
        Box(modifier = Modifier.size(140.dp).clip(RoundedCornerShape(AppRadius.md)).skeletonBone())
        Spacer(Modifier.height(AppSpacing.s8))
        Box(modifier = Modifier.width(110.dp).height(14.dp).clip(RoundedCornerShape(AppRadius.xs)).skeletonBone())
        Spacer(Modifier.height(AppSpacing.s4))
        Box(modifier = Modifier.width(72.dp).height(12.dp).clip(RoundedCornerShape(AppRadius.xs)).skeletonBone())
    }
}

@Composable
fun OnlineArtistsForYouSkeleton(modifier: Modifier = Modifier) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = AppSpacing.s20),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.s14),
        modifier = modifier.fillMaxWidth(),
    ) {
        items(5) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(modifier = Modifier.size(84.dp).clip(CircleShape).skeletonBone())
                Spacer(Modifier.height(AppSpacing.s8))
                Box(modifier = Modifier.width(68.dp).height(12.dp).clip(RoundedCornerShape(AppRadius.xs)).skeletonBone())
            }
        }
    }
}

@Composable
fun QuickPicksSkeleton(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = AppSpacing.s20),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.s10),
    ) {
        repeat(4) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.size(48.dp).clip(RoundedCornerShape(AppRadius.sm)).skeletonBone())
                Spacer(Modifier.width(AppSpacing.s12))
                Column {
                    Box(modifier = Modifier.width(180.dp).height(14.dp).clip(RoundedCornerShape(AppRadius.xs)).skeletonBone())
                    Spacer(Modifier.height(AppSpacing.s4))
                    Box(modifier = Modifier.width(110.dp).height(12.dp).clip(RoundedCornerShape(AppRadius.xs)).skeletonBone())
                }
            }
        }
    }
}

@Composable
fun OfflineCardRowSkeleton(modifier: Modifier = Modifier) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = AppSpacing.s20),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.s12),
        modifier = modifier.fillMaxWidth(),
    ) {
        items(4) { OnlineCardSkeleton() }
    }
}

@Composable
fun OnlineHomeSkeleton(modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(AppSpacing.s20)) {
        HomeHeaderSkeleton()
        OnlineMoodChipsSkeleton()
        QuickPicksSkeleton()
        OnlineArtistsForYouSkeleton()
        OfflineCardRowSkeleton()
    }
}

@Composable
fun OfflineHomeSkeleton(modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(AppSpacing.s20)) {
        HomeHeaderSkeleton()
        QuickPicksSkeleton()
        OfflineCardRowSkeleton()
    }
}

@Composable
fun HomeSkeleton(isOnline: Boolean = false, modifier: Modifier = Modifier) {
    if (isOnline) OnlineHomeSkeleton(modifier) else OfflineHomeSkeleton(modifier)
}

@Composable
fun SongsSkeleton(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxSize().padding(horizontal = AppSpacing.s20),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.s12),
    ) {
        repeat(10) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.size(48.dp).clip(RoundedCornerShape(AppRadius.sm)).skeletonBone())
                Spacer(Modifier.width(AppSpacing.s12))
                Column {
                    Box(modifier = Modifier.width(190.dp).height(14.dp).clip(RoundedCornerShape(AppRadius.xs)).skeletonBone())
                    Spacer(Modifier.height(AppSpacing.s4))
                    Box(modifier = Modifier.width(120.dp).height(12.dp).clip(RoundedCornerShape(AppRadius.xs)).skeletonBone())
                }
            }
        }
    }
}

@Composable
fun LoadStateSwitcher(
    isLoading: Boolean,
    skeleton: @Composable () -> Unit,
    content: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedContent(
        targetState = isLoading,
        transitionSpec = { fadeIn(tween(220)).togetherWith(fadeOut(tween(180))) },
        label = "loadStateSwitcher",
        modifier = modifier,
    ) { loading ->
        if (loading) skeleton() else content()
    }
}
