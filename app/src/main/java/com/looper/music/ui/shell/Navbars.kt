package com.looper.music.ui.shell

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.core.defaults.NavbarStyle
import com.looper.music.core.motion.subtlePressScale
import com.looper.music.core.navigation.RootTab
import com.looper.music.core.theme.AppDurations
import com.looper.music.core.theme.AppFonts
import com.looper.music.core.theme.AppIcons
import com.looper.music.core.theme.LooperAssetIcon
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
fun LooperNavbar(
    style: NavbarStyle,
    selectedTab: RootTab,
    onSelectTab: (RootTab) -> Unit,
    blurEnabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val compact = isCompactShellHeight()
    val shouldBlur = navbarShouldBlur(style, blurEnabled)

    when (style) {
        NavbarStyle.Premium -> PremiumNavbar(selectedTab, onSelectTab, compact, modifier)
        NavbarStyle.Classic -> ClassicNavbar(selectedTab, onSelectTab, compact, modifier)
        NavbarStyle.Capsule -> CapsuleNavbar(selectedTab, onSelectTab, compact, shouldBlur, modifier)
        NavbarStyle.Minimal -> MinimalNavbar(selectedTab, onSelectTab, compact, shouldBlur, modifier)
        NavbarStyle.Dock -> DockNavbar(selectedTab, onSelectTab, compact, shouldBlur, modifier)
    }
}

@Composable
private fun PremiumNavbar(
    selectedTab: RootTab,
    onSelectTab: (RootTab) -> Unit,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val tabs = RootTab.visibleTabs(NavbarStyle.Premium)
    val iconSize = if (compact) 14.45.dp else 17.dp
    val labelSize = if (compact) 10.2.sp else 11.9.sp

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
            val tint by animateColorAsState(
                targetValue = if (active) Color.White else Color(0xFF666666),
                animationSpec = tween(AppDurations.short3),
                label = "premiumTint",
            )
            val iconScale by animateFloatAsState(
                targetValue = if (active) 1.06f else 1f,
                animationSpec = spring(dampingRatio = 0.85f, stiffness = 460f),
                label = "premiumScale",
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .subtlePressScale(pressedScale = 0.92f)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {
                        TouchHaptics.selection(view)
                        onSelectTab(tab)
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                LooperAssetIcon(
                    assetPath = iconForTab(tab, active),
                    tint = tint,
                    size = iconSize,
                    modifier = Modifier.graphicsLayer {
                        scaleX = iconScale
                        scaleY = iconScale
                    },
                )
                Spacer(Modifier.height(if (compact) 3.dp else 6.dp))
                Text(
                    text = tab.label,
                    fontFamily = AppFonts.family(AppFonts.JOST),
                    fontSize = labelSize,
                    fontWeight = FontWeight.Medium,
                    color = tint,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun ClassicNavbar(
    selectedTab: RootTab,
    onSelectTab: (RootTab) -> Unit,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val primary = MaterialTheme.colorScheme.primary
    val tabs = RootTab.visibleTabs(NavbarStyle.Classic) // Home, Songs, Library
    val iconSize = if (compact) (19f * 0.78f * 0.85f).dp else (19f * 0.85f).dp
    val fontSize = if (compact) (14f * 0.85f).sp else (17f * 0.85f).sp
    val leftEnd = RoundedCornerShape(topStart = 36.dp, bottomStart = 36.dp, topEnd = 12.dp, bottomEnd = 12.dp)
    val rightEnd = RoundedCornerShape(topStart = 12.dp, bottomStart = 12.dp, topEnd = 36.dp, bottomEnd = 36.dp)
    val midShape = RoundedCornerShape(12.dp)
    val selectedIndex = tabs.indexOf(selectedTab).coerceAtLeast(0)

    @Composable
    fun NavItemContent(tab: RootTab, active: Boolean) {
        val contentColor by animateColorAsState(
            targetValue = if (active) primary else Color.White.copy(alpha = 0.40f),
            animationSpec = tween(AppDurations.medium2),
            label = "classicColor",
        )
        val iconScale by animateFloatAsState(
            targetValue = if (active) 1.05f else 1f,
            animationSpec = tween(AppDurations.medium2),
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
            Spacer(Modifier.width(8.dp))
            Text(
                text = tab.label,
                fontFamily = AppFonts.family(AppFonts.JOST),
                fontSize = fontSize,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                letterSpacing = 0.2.sp,
                color = contentColor,
                maxLines = 1,
            )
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
        horizontalArrangement = Arrangement.spacedBy(5.1.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when (selectedIndex) {
            0 -> {
                // Home selected: Home isolated (flex 3), Songs + Library share pill (flex 6)
                Box(
                    modifier = Modifier
                        .weight(3f)
                        .fillMaxHeight()
                        .clip(leftEnd)
                        .background(Color.White.copy(alpha = 0.08f))
                        .border(0.8.dp, Color.White.copy(alpha = 0.06f), leftEnd)
                        .clickable {
                            TouchHaptics.selection(view)
                            onSelectTab(tabs[0])
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    NavItemContent(tabs[0], active = true)
                }
                Row(
                    modifier = Modifier
                        .weight(6f)
                        .fillMaxHeight()
                        .clip(rightEnd)
                        .background(Color.White.copy(alpha = 0.05f))
                        .border(0.8.dp, Color.White.copy(alpha = 0.06f), rightEnd),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    for (idx in 1..2) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clickable {
                                    TouchHaptics.selection(view)
                                    onSelectTab(tabs[idx])
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            NavItemContent(tabs[idx], active = false)
                        }
                    }
                }
            }
            2 -> {
                // Library selected: Home + Songs share pill (flex 6), Library isolated (flex 3)
                Row(
                    modifier = Modifier
                        .weight(6f)
                        .fillMaxHeight()
                        .clip(leftEnd)
                        .background(Color.White.copy(alpha = 0.05f))
                        .border(0.8.dp, Color.White.copy(alpha = 0.06f), leftEnd),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    for (idx in 0..1) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clickable {
                                    TouchHaptics.selection(view)
                                    onSelectTab(tabs[idx])
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            NavItemContent(tabs[idx], active = false)
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .weight(3f)
                        .fillMaxHeight()
                        .clip(rightEnd)
                        .background(Color.White.copy(alpha = 0.08f))
                        .border(0.8.dp, Color.White.copy(alpha = 0.06f), rightEnd)
                        .clickable {
                            TouchHaptics.selection(view)
                            onSelectTab(tabs[2])
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    NavItemContent(tabs[2], active = true)
                }
            }
            else -> {
                // Songs selected: all three stand alone (flex 3 each)
                tabs.forEachIndexed { index, tab ->
                    val active = index == selectedIndex
                    val shape = when (index) {
                        0 -> leftEnd
                        tabs.lastIndex -> rightEnd
                        else -> midShape
                    }
                    Box(
                        modifier = Modifier
                            .weight(3f)
                            .fillMaxHeight()
                            .clip(shape)
                            .background(Color.White.copy(alpha = if (active) 0.08f else 0.05f))
                            .border(0.8.dp, Color.White.copy(alpha = 0.06f), shape)
                            .clickable {
                                TouchHaptics.selection(view)
                                onSelectTab(tab)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        NavItemContent(tab, active = active)
                    }
                }
            }
        }
    }
}

@Composable
private fun CapsuleNavbar(
    selectedTab: RootTab,
    onSelectTab: (RootTab) -> Unit,
    compact: Boolean,
    shouldBlur: Boolean,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val tabs = RootTab.visibleTabs(NavbarStyle.Capsule)
    val pillH = if (compact) 52.dp else 60.dp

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
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(pillH)
                .shadow(30.dp, RoundedCornerShape(28.dp), ambientColor = Color.Black.copy(alpha = 0.80f))
                .clip(RoundedCornerShape(28.dp))
                .background(if (shouldBlur) Color(0x990A0A0A) else Color(0xFF0A0A0A))
                .border(1.dp, Color.White.copy(alpha = 0.07f), RoundedCornerShape(28.dp))
                .padding(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEach { tab ->
                val active = tab == selectedTab
                val weight by animateFloatAsState(
                    targetValue = if (active) 2.2f else 1.0f,
                    animationSpec = tween(AppDurations.medium3),
                    label = "capsuleWeight",
                )
                val tint by animateColorAsState(
                    targetValue = if (active) Color.White else Color(0xFF6B6B6B),
                    animationSpec = tween(AppDurations.short4),
                    label = "capsuleTint",
                )
                val pillColor by animateColorAsState(
                    targetValue = if (active) Color(0xFF1F1F1F) else Color.Transparent,
                    animationSpec = tween(AppDurations.short4),
                    label = "capsuleBg",
                )
                Row(
                    modifier = Modifier
                        .weight(weight)
                        .fillMaxHeight()
                        .subtlePressScale(pressedScale = 0.94f)
                        .clip(RoundedCornerShape(24.dp))
                        .background(pillColor)
                        .animateContentSize(animationSpec = tween(AppDurations.medium3))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            TouchHaptics.selection(view)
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
                        enter = fadeIn(tween(180)) + scaleIn(tween(180), initialScale = 0.9f),
                        exit = fadeOut(tween(120)) + scaleOut(tween(120), targetScale = 0.9f),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Spacer(Modifier.width(7.dp))
                            Text(
                                text = tab.label,
                                fontFamily = AppFonts.family(AppFonts.JOST),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MinimalNavbar(
    selectedTab: RootTab,
    onSelectTab: (RootTab) -> Unit,
    compact: Boolean,
    shouldBlur: Boolean,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val tabs = RootTab.visibleTabs(NavbarStyle.Minimal)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .height(navbarHeight(NavbarStyle.Minimal, compact))
            .background(if (shouldBlur) Color(0x73000000) else Color.Transparent),
    ) {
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
                val tint by animateColorAsState(
                    targetValue = if (active) Color.White else Color(0xFF5C5C5C),
                    animationSpec = tween(AppDurations.short3),
                    label = "minimalTint",
                )
                val dotColor by animateColorAsState(
                    targetValue = if (active) Color.White else Color.Transparent,
                    animationSpec = tween(AppDurations.short4),
                    label = "minimalDot",
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .subtlePressScale(pressedScale = 0.92f)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            TouchHaptics.selection(view)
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
                    Spacer(Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .width(16.dp)
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(dotColor),
                    )
                }
            }
        }
    }
}

@Composable
private fun DockNavbar(
    selectedTab: RootTab,
    onSelectTab: (RootTab) -> Unit,
    compact: Boolean,
    shouldBlur: Boolean,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val tabs = RootTab.visibleTabs(NavbarStyle.Dock)
    val pillH = if (compact) 54.dp else 70.dp
    val highlightH = if (compact) 40.dp else 51.dp
    val selectedIndex = tabs.indexOf(selectedTab).coerceAtLeast(0)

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
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(pillH)
                .clip(RoundedCornerShape(pillH / 2f))
                .background(if (shouldBlur) Color(0xCC181819) else Color(0xFF181818))
                .padding(horizontal = 14.5.dp),
        ) {
            val slotW = maxWidth / tabs.size
            val offsetX: Dp by animateDpAsState(
                targetValue = slotW * selectedIndex,
                animationSpec = spring(dampingRatio = 0.85f, stiffness = 420f),
                label = "dockSlide",
            )

            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .offset(x = offsetX)
                    .width(slotW)
                    .height(highlightH)
                    .clip(RoundedCornerShape(highlightH / 2f))
                    .background(Color(0xFFD9D9D9).copy(alpha = 0.15f)),
            )

            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                tabs.forEach { tab ->
                    val active = tab == selectedTab
                    val tint by animateColorAsState(
                        targetValue = if (active) Color.White else Color.White.copy(alpha = 0.30f),
                        animationSpec = tween(AppDurations.short4),
                        label = "dockTint",
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .subtlePressScale(pressedScale = 0.90f)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) {
                                TouchHaptics.selection(view)
                                onSelectTab(tab)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        LooperAssetIcon(
                            assetPath = iconForTab(tab, active),
                            tint = tint,
                            size = if (compact) 19.dp else 22.dp,
                        )
                    }
                }
            }
        }
    }
}
