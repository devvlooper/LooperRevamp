package com.looper.music.ui.shell

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.R
import com.looper.music.core.defaults.NavbarStyle
import com.looper.music.core.motion.subtlePressScale
import com.looper.music.core.navigation.RootTab
import com.looper.music.core.theme.AppColors
import com.looper.music.core.theme.AppCurves
import com.looper.music.core.theme.AppDurations
import com.looper.music.core.theme.AppFonts
import com.looper.music.core.theme.AppIcons
import com.looper.music.core.theme.AppRadius
import com.looper.music.core.theme.AppSpacing
import com.looper.music.core.theme.LooperAssetIcon
import com.looper.music.core.theme.s
import com.looper.music.core.theme.ts
import com.looper.music.platform.TouchHaptics

private fun iconForTab(tab: RootTab, active: Boolean): String {
    val base = when (tab) {
        RootTab.Home -> AppIcons.home
        RootTab.Search -> AppIcons.search
        RootTab.Songs -> AppIcons.songs
        RootTab.Library -> AppIcons.library
    }
    return if (active) AppIcons.active(base) else base
}

@Composable
private fun labelForTab(tab: RootTab): String = when (tab) {
    RootTab.Home -> stringResource(R.string.home)
    RootTab.Search -> stringResource(R.string.search)
    RootTab.Songs -> stringResource(R.string.songs)
    RootTab.Library -> stringResource(R.string.library)
}

/**
 * Renders a frosted/blurred background layer underneath crisp foreground content on API 31+,
 * falling back cleanly to [fallbackColor] when blur is off or API < 31.
 */
@Composable
private fun GlassBackdropSurface(
    shape: Shape,
    useBlur: Boolean,
    blurSigma: Float,
    blurFill: Color,
    fallbackColor: Color,
    borderColor: Color? = null,
    borderWidth: Dp = 1.dp,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val activeBlur = useBlur && supportsPlatformBlur() && blurSigma > 0f
    val fill = if (useBlur) blurFill else fallbackColor

    Box(
        modifier = modifier
            .clip(shape)
            .then(
                if (borderColor != null) Modifier.border(borderWidth, borderColor, shape)
                else Modifier,
            ),
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .then(if (activeBlur) Modifier.blur(blurSigma.coerceIn(0f, 32f).dp) else Modifier)
                .background(fill),
        )
        content()
    }
}

@Composable
fun LooperNavbar(
    style: NavbarStyle,
    selectedTab: RootTab,
    onSelectTab: (RootTab) -> Unit,
    blurEnabled: Boolean = true,
    blurSigma: Float = kNavbarBlurIntensity,
    modifier: Modifier = Modifier,
) {
    val compact = isCompactShellHeight()
    val shouldBlur = navbarShouldBlur(style, blurEnabled)

    when (style) {
        NavbarStyle.Premium -> PremiumNavbar(selectedTab, onSelectTab, compact, modifier)
        NavbarStyle.Classic -> ClassicNavbar(selectedTab, onSelectTab, compact, shouldBlur, blurSigma, modifier)
        NavbarStyle.Capsule -> CapsuleNavbar(selectedTab, onSelectTab, compact, shouldBlur, blurSigma, modifier)
        NavbarStyle.Minimal -> MinimalNavbar(selectedTab, onSelectTab, compact, shouldBlur, blurSigma, modifier)
        NavbarStyle.Dock -> DockNavbar(selectedTab, onSelectTab, compact, shouldBlur, blurSigma, modifier)
    }
}

/**
 * 01 · Premium navbar (`premium_navbar.dart`): transparent surface over bottom scrim,
 * 4 tabs (`Home, Search, Songs, Library`).
 */
@Composable
private fun PremiumNavbar(
    selectedTab: RootTab,
    onSelectTab: (RootTab) -> Unit,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val tabs = RootTab.visibleTabs(NavbarStyle.Premium)
    val iconSize = (if (compact) 17f else 20f).s
    val labelSize = (if (compact) 12f else 14f).ts

    Row(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .height(navbarHeight(NavbarStyle.Premium, compact))
            .padding(
                start = 20.dp,
                top = if (compact) 6.dp else 22.dp,
                end = 20.dp,
                bottom = if (compact) 4.dp else 10.dp,
            ),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tabs.forEach { tab ->
            val active = tab == selectedTab
            val label = labelForTab(tab)
            val tint by animateColorAsState(
                targetValue = if (active) Color.White else Color(0xFF666666),
                animationSpec = tween(durationMillis = AppDurations.Medium1, easing = AppCurves.standard),
                label = "premiumTint",
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .subtlePressScale(pressedScale = 0.92f)
                    .semantics { selected = active }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Tab,
                        onClickLabel = label,
                    ) {
                        TouchHaptics.tick(view)
                        onSelectTab(tab)
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                LooperAssetIcon(
                    assetPath = iconForTab(tab, active),
                    tint = tint,
                    size = iconSize,
                )
                Spacer(Modifier.height(if (compact) 3.dp else 6.dp))
                Text(
                    text = label,
                    fontFamily = AppFonts.family(AppFonts.JOST),
                    fontSize = labelSize,
                    lineHeight = labelSize,
                    fontWeight = FontWeight.Medium,
                    color = tint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * 02 · Classic navbar (`classic_navbar.dart`): 3 morphing pill tabs (`Home, Songs, Library`),
 * `6.s` gaps, selected tab in its own pill with accent color.
 */
@Composable
private fun ClassicNavbar(
    selectedTab: RootTab,
    onSelectTab: (RootTab) -> Unit,
    compact: Boolean,
    shouldBlur: Boolean,
    blurSigma: Float,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val primary = MaterialTheme.colorScheme.primary
    val surfaceFallback = MaterialTheme.colorScheme.surfaceContainer
    val tabs = RootTab.visibleTabs(NavbarStyle.Classic) // Home, Songs, Library
    val iconSize = (if (compact) AppIcons.navbarIcon.value * 0.78f else AppIcons.navbarIcon.value).s
    val fontSize = (if (compact) 14f else 17f).ts
    val leftEnd = RoundedCornerShape(
        topStart = AppRadius.x6l,
        bottomStart = AppRadius.x6l,
        topEnd = AppRadius.lg,
        bottomEnd = AppRadius.lg,
    )
    val rightEnd = RoundedCornerShape(
        topStart = AppRadius.lg,
        bottomStart = AppRadius.lg,
        topEnd = AppRadius.x6l,
        bottomEnd = AppRadius.x6l,
    )
    val midShape = RoundedCornerShape(AppRadius.lg)
    val selectedIndex = tabs.indexOf(selectedTab).coerceAtLeast(0)

    @Composable
    fun NavItemContent(tab: RootTab, active: Boolean) {
        val label = labelForTab(tab)
        val targetColor = if (active) primary else Color.White.copy(alpha = 0.40f)
        val contentColor by animateColorAsState(
            targetValue = targetColor,
            animationSpec = tween(durationMillis = AppDurations.medium2, easing = AppCurves.standard),
            label = "classicColor",
        )
        val iconScale by animateFloatAsState(
            targetValue = if (active) 1.05f else 1f,
            animationSpec = tween(durationMillis = AppDurations.medium2, easing = AppCurves.standard),
            label = "classicScale",
        )
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 6.dp),
        ) {
            LooperAssetIcon(
                assetPath = iconForTab(tab, active),
                tint = contentColor,
                size = iconSize,
                modifier = Modifier.graphicsLayer {
                    scaleX = iconScale
                    scaleY = iconScale
                },
            )
            Spacer(Modifier.width(AppSpacing.s8))
            Text(
                text = label,
                fontFamily = AppFonts.family(AppFonts.JOST),
                fontSize = fontSize,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                letterSpacing = 0.2.sp,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }

    @Composable
    fun ClassicPill(
        shape: Shape,
        isSelected: Boolean,
        modifier: Modifier = Modifier,
        onClick: (() -> Unit)? = null,
        content: @Composable BoxScope.() -> Unit,
    ) {
        val blurFill = if (isSelected) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.05f)
        val nonBlurFill = if (isSelected) AppColors.Grey1F else surfaceFallback
        val baseMod = modifier
            .fillMaxHeight()
            .then(if (isSelected) Modifier.shadow(15.dp, shape, ambientColor = Color.Black.copy(alpha = 0.40f)) else Modifier)
            .then(
                if (onClick != null) {
                    Modifier
                        .subtlePressScale(pressedScale = 0.95f)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onClick,
                        )
                } else {
                    Modifier
                },
            )
        GlassBackdropSurface(
            shape = shape,
            useBlur = shouldBlur,
            blurSigma = blurSigma,
            blurFill = blurFill,
            fallbackColor = nonBlurFill,
            borderColor = Color.White.copy(alpha = 0.05f),
            borderWidth = 0.8.dp,
            modifier = baseMod,
        ) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center, content = content)
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .height(navbarHeight(NavbarStyle.Classic, compact))
            .padding(
                start = 16.dp,
                top = 2.dp,
                end = 16.dp,
                bottom = if (compact) 8.dp else 16.dp,
            ),
        horizontalArrangement = Arrangement.spacedBy(6.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when (selectedIndex) {
            0 -> {
                ClassicPill(
                    shape = leftEnd,
                    isSelected = true,
                    modifier = Modifier.weight(3f),
                    onClick = {
                        TouchHaptics.tick(view)
                        onSelectTab(tabs[0])
                    },
                ) {
                    NavItemContent(tabs[0], active = true)
                }
                ClassicPill(
                    shape = rightEnd,
                    isSelected = false,
                    modifier = Modifier.weight(6f),
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        for (idx in 1..2) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                    ) {
                                        TouchHaptics.tick(view)
                                        onSelectTab(tabs[idx])
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                NavItemContent(tabs[idx], active = false)
                            }
                        }
                    }
                }
            }

            2 -> {
                ClassicPill(
                    shape = leftEnd,
                    isSelected = false,
                    modifier = Modifier.weight(6f),
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        for (idx in 0..1) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                    ) {
                                        TouchHaptics.tick(view)
                                        onSelectTab(tabs[idx])
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                NavItemContent(tabs[idx], active = false)
                            }
                        }
                    }
                }
                ClassicPill(
                    shape = rightEnd,
                    isSelected = true,
                    modifier = Modifier.weight(3f),
                    onClick = {
                        TouchHaptics.tick(view)
                        onSelectTab(tabs[2])
                    },
                ) {
                    NavItemContent(tabs[2], active = true)
                }
            }

            else -> {
                tabs.forEachIndexed { index, tab ->
                    val active = index == selectedIndex
                    val shape = when (index) {
                        0 -> leftEnd
                        tabs.lastIndex -> rightEnd
                        else -> midShape
                    }
                    ClassicPill(
                        shape = shape,
                        isSelected = active,
                        modifier = Modifier.weight(3f),
                        onClick = {
                            TouchHaptics.tick(view)
                            onSelectTab(tab)
                        },
                    ) {
                        NavItemContent(tab, active = active)
                    }
                }
            }
        }
    }
}

/**
 * 03 · Floating Capsule navbar (`capsule_navbar.dart`): dark `#0A0A0A` pill with `#1F1F1F`
 * active tab pill that expands its flex (2.2 vs 1.0) to reveal the label.
 */
@Composable
private fun CapsuleNavbar(
    selectedTab: RootTab,
    onSelectTab: (RootTab) -> Unit,
    compact: Boolean,
    shouldBlur: Boolean,
    blurSigma: Float,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val tabs = RootTab.visibleTabs(NavbarStyle.Capsule)
    val pillH = if (compact) 52.dp else 60.dp
    val pillShape = RoundedCornerShape(AppRadius.x4l)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .height(navbarHeight(NavbarStyle.Capsule, compact))
            .padding(
                start = 28.dp,
                top = if (compact) 8.dp else 14.dp,
                end = 28.dp,
                bottom = if (compact) 10.dp else 18.dp,
            ),
        contentAlignment = Alignment.Center,
    ) {
        GlassBackdropSurface(
            shape = pillShape,
            useBlur = shouldBlur,
            blurSigma = blurSigma,
            blurFill = Color(0x990A0A0A),
            fallbackColor = AppColors.Grey0A,
            borderColor = Color.White.copy(alpha = 0.07f),
            borderWidth = 1.dp,
            modifier = Modifier
                .fillMaxWidth()
                .height(pillH)
                .shadow(
                    elevation = 30.dp,
                    shape = pillShape,
                    ambientColor = Color.Black.copy(alpha = 0.80f),
                    spotColor = Color.Black.copy(alpha = 0.80f),
                ),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(AppSpacing.s6),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.s4),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                tabs.forEach { tab ->
                    val active = tab == selectedTab
                    val label = labelForTab(tab)
                    val weight by animateFloatAsState(
                        targetValue = if (active) 2.2f else 1.0f,
                        animationSpec = tween(AppDurations.medium3, easing = AppCurves.standard),
                        label = "capsuleWeight",
                    )
                    val tint by animateColorAsState(
                        targetValue = if (active) Color.White else Color(0xFF6B6B6B),
                        animationSpec = tween(AppDurations.medium1, easing = AppCurves.standard),
                        label = "capsuleTint",
                    )
                    val pillColor by animateColorAsState(
                        targetValue = if (active) AppColors.Grey1F else Color.Transparent,
                        animationSpec = tween(AppDurations.medium1, easing = AppCurves.standard),
                        label = "capsuleBg",
                    )
                    Row(
                        modifier = Modifier
                            .weight(weight)
                            .fillMaxHeight()
                            .subtlePressScale(pressedScale = 0.94f)
                            .clip(RoundedCornerShape(AppRadius.xxxl))
                            .background(pillColor)
                            .animateContentSize(
                                animationSpec = tween(AppDurations.medium3, easing = AppCurves.standard),
                            )
                            .semantics { selected = active }
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                role = Role.Tab,
                                onClickLabel = label,
                            ) {
                                TouchHaptics.tick(view)
                                onSelectTab(tab)
                            },
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LooperAssetIcon(
                            assetPath = iconForTab(tab, active),
                            tint = tint,
                            size = 20.dp,
                        )
                        AnimatedVisibility(
                            visible = active,
                            enter = fadeIn(tween(180, easing = AppCurves.standard)) +
                                scaleIn(tween(180, easing = AppCurves.standard), initialScale = 0.9f),
                            exit = fadeOut(tween(120, easing = AppCurves.exit)) +
                                scaleOut(tween(120, easing = AppCurves.exit), targetScale = 0.9f),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Spacer(Modifier.width(AppSpacing.s8))
                                Text(
                                    text = label,
                                    fontFamily = AppFonts.family(AppFonts.JOST),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 04 · Minimal Line navbar (`minimal_navbar.dart`): 1dp hairline across top, icons only with
 * an animated `16x3.dp` white indicator bar under the active tab.
 */
@Composable
private fun MinimalNavbar(
    selectedTab: RootTab,
    onSelectTab: (RootTab) -> Unit,
    compact: Boolean,
    shouldBlur: Boolean,
    blurSigma: Float,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val tabs = RootTab.visibleTabs(NavbarStyle.Minimal)

    GlassBackdropSurface(
        shape = RectangleShape,
        useBlur = shouldBlur,
        blurSigma = blurSigma,
        blurFill = Color.Black.copy(alpha = 0.45f),
        fallbackColor = Color.Transparent,
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .height(navbarHeight(NavbarStyle.Minimal, compact)),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(Color.White.copy(alpha = 0.06f)),
            )
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        start = 24.dp,
                        top = if (compact) 6.dp else 14.dp,
                        end = 24.dp,
                        bottom = if (compact) 6.dp else 20.dp,
                    ),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                tabs.forEach { tab ->
                    val active = tab == selectedTab
                    val label = labelForTab(tab)
                    val tint by animateColorAsState(
                        targetValue = if (active) Color.White else Color(0xFF5C5C5C),
                        animationSpec = tween(AppDurations.medium2, easing = AppCurves.standard),
                        label = "minimalTint",
                    )
                    val pillWidth by animateDpAsState(
                        targetValue = if (active) 16.dp else 0.dp,
                        animationSpec = tween(AppDurations.medium2, easing = AppCurves.standard),
                        label = "minimalPillWidth",
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .subtlePressScale(pressedScale = 0.92f)
                            .semantics { selected = active }
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                role = Role.Tab,
                                onClickLabel = label,
                            ) {
                                TouchHaptics.tick(view)
                                onSelectTab(tab)
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        LooperAssetIcon(
                            assetPath = iconForTab(tab, active),
                            tint = tint,
                            size = 23.dp,
                        )
                        Spacer(Modifier.height(AppSpacing.s8))
                        Box(
                            modifier = Modifier
                                .width(pillWidth)
                                .height(3.dp)
                                .clip(RoundedCornerShape(AppRadius.xxs))
                                .background(Color.White),
                        )
                    }
                }
            }
        }
    }
}

/**
 * 05 · Dock navbar (`dock_navbar.dart`): 70dp `#181819` pill, 21dp from the sides, four icon-only
 * tabs and a white-15% (`#D9D9D9 @ 0.15`) highlight (`slotW + 6.dp` wide) that slides behind
 * the active tab in `320ms`.
 */
@Composable
private fun DockNavbar(
    selectedTab: RootTab,
    onSelectTab: (RootTab) -> Unit,
    compact: Boolean,
    shouldBlur: Boolean,
    blurSigma: Float,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val tabs = RootTab.visibleTabs(NavbarStyle.Dock)
    val pillH = if (compact) 54.dp else 70.dp
    val highlightH = if (compact) 40.dp else 51.dp
    val iconSize = if (compact) 19.dp else 22.dp
    val selectedIndex = tabs.indexOf(selectedTab).coerceAtLeast(0)
    val pillShape = RoundedCornerShape(pillH / 2f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .height(navbarHeight(NavbarStyle.Dock, compact))
            .padding(
                start = 21.dp,
                top = if (compact) 10.dp else 19.dp,
                end = 21.dp,
                bottom = if (compact) 14.dp else 18.dp,
            ),
        contentAlignment = Alignment.Center,
    ) {
        GlassBackdropSurface(
            shape = pillShape,
            useBlur = shouldBlur,
            blurSigma = blurSigma,
            blurFill = Color(0xCC181819),
            fallbackColor = AppColors.Grey18,
            modifier = Modifier
                .fillMaxWidth()
                .height(pillH),
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.5.dp),
            ) {
                val slotW = maxWidth / tabs.size
                val offsetX: Dp by animateDpAsState(
                    targetValue = slotW * selectedIndex - 3.dp,
                    animationSpec = tween(durationMillis = 320, easing = AppCurves.standard),
                    label = "dockSlide",
                )

                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .offset(x = offsetX)
                        .width(slotW + 6.dp)
                        .height(highlightH)
                        .clip(RoundedCornerShape(highlightH / 2f))
                        .background(AppColors.GreyD9.copy(alpha = 0.15f)),
                )

                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    tabs.forEach { tab ->
                        val active = tab == selectedTab
                        val label = labelForTab(tab)
                        val tint by animateColorAsState(
                            targetValue = if (active) Color.White else Color.White.copy(alpha = 0.30f),
                            animationSpec = tween(AppDurations.short4, easing = AppCurves.standard),
                            label = "dockTint",
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .subtlePressScale(pressedScale = 0.90f)
                                .semantics { selected = active }
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    role = Role.Tab,
                                    onClickLabel = label,
                                ) {
                                    TouchHaptics.tick(view)
                                    onSelectTab(tab)
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            LooperAssetIcon(
                                assetPath = iconForTab(tab, active),
                                tint = tint,
                                size = iconSize,
                            )
                        }
                    }
                }
            }
        }
    }
}
