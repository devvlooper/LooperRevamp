package com.looper.music.ui.sheets

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.SheetState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.core.motion.subtlePressScale
import com.looper.music.core.theme.AppCurves
import com.looper.music.core.theme.AppDurations

/**
 * Single source of truth for all menus, dropdowns, and bottom sheets across Looper,
 * matching `docs/Lyrics_screen/Lyrics_menu_1.svg`.
 *
 * Changing tokens or components here updates every menu across the entire app.
 */
object AppMenuTheme {
    val SheetBackground = Color(0xFF0D0D0D)
    val CardBackground = Color(0xFF181819)
    val ControlBackground = Color(0xFF262626)
    val ControlButtonBackground = Color(0xFF373737)
    val SelectedPillBackground = Color(0xFFCCCCCC)
    val SelectedPillContent = Color.Black
    val DividerColor = Color.White.copy(alpha = 0.05f)
    val PrimaryText = Color.White
    val SecondaryText = Color.White.copy(alpha = 0.50f)
    val DragHandleColor = Color.White.copy(alpha = 0.80f)
    val ScrimColor = Color.Black.copy(alpha = 0.56f)

    val SheetTopRadius = 48.dp
    val CardRadius = 15.dp
    val ControlRadius = 10.dp
    val ControlButtonRadius = 6.dp
    val PillRadius = 19.5.dp
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppMenuSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    title: String? = null,
    scrollable: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    AppBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        sheetState = sheetState,
        containerColor = AppMenuTheme.SheetBackground,
    ) {
        val scrollMod = if (scrollable) Modifier.verticalScroll(rememberScrollState()) else Modifier
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(scrollMod)
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!title.isNullOrBlank()) {
                Text(
                    text = title,
                    color = AppMenuTheme.PrimaryText,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 2.dp, vertical = 2.dp),
                )
            }
            content()
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
fun AppMenuCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val clickMod = if (onClick != null) {
        Modifier
            .subtlePressScale(pressedScale = 0.975f)
            .clickable(onClick = onClick)
    } else {
        Modifier
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(clickMod)
            .clip(RoundedCornerShape(AppMenuTheme.CardRadius))
            .background(AppMenuTheme.CardBackground)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content,
    )
}

@Composable
fun AppMenuActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    iconTint: Color = AppMenuTheme.PrimaryText,
    showChevron: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .subtlePressScale(pressedScale = 0.975f)
            .clip(RoundedCornerShape(AppMenuTheme.CardRadius))
            .background(AppMenuTheme.CardBackground)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = AppMenuTheme.PrimaryText,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = AppMenuTheme.SecondaryText,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (showChevron) {
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = AppMenuTheme.SecondaryText,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
fun AppMenuToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .subtlePressScale(pressedScale = 0.98f)
            .clip(RoundedCornerShape(AppMenuTheme.CardRadius))
            .background(AppMenuTheme.CardBackground)
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = AppMenuTheme.PrimaryText, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(14.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = AppMenuTheme.PrimaryText,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = AppMenuTheme.SecondaryText,
                    fontSize = 12.sp,
                )
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
fun AppMenuInfoRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AppMenuTheme.CardRadius))
            .background(AppMenuTheme.CardBackground)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = AppMenuTheme.SecondaryText,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
        )
        Text(
            text = value,
            color = AppMenuTheme.PrimaryText,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
fun AppMenuPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pillBg by animateColorAsState(
        targetValue = if (selected) AppMenuTheme.SelectedPillBackground else AppMenuTheme.ControlBackground,
        animationSpec = tween(AppDurations.Short4, easing = AppCurves.emphasized),
        label = "menuPillBg",
    )
    val pillText by animateColorAsState(
        targetValue = if (selected) AppMenuTheme.SelectedPillContent else AppMenuTheme.SecondaryText,
        animationSpec = tween(AppDurations.Short4, easing = AppCurves.emphasized),
        label = "menuPillText",
    )
    Box(
        modifier = modifier
            .height(39.dp)
            .subtlePressScale(pressedScale = 0.95f)
            .clip(RoundedCornerShape(AppMenuTheme.PillRadius))
            .background(pillBg)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = pillText,
        )
    }
}

@Composable
fun AppMenuStepper(
    valueText: String,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    onReset: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .width(143.dp)
            .height(39.dp)
            .clip(RoundedCornerShape(AppMenuTheme.ControlRadius))
            .background(AppMenuTheme.ControlBackground)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Box(
            modifier = Modifier
                .size(31.dp)
                .subtlePressScale(pressedScale = 0.90f)
                .clip(RoundedCornerShape(AppMenuTheme.ControlButtonRadius))
                .background(AppMenuTheme.ControlButtonBackground)
                .clickable(onClick = onDecrement),
            contentAlignment = Alignment.Center,
        ) {
            Text("−", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = AppMenuTheme.PrimaryText)
        }
        Text(
            text = valueText,
            color = AppMenuTheme.SecondaryText,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = if (onReset != null) Modifier.clickable(onClick = onReset) else Modifier,
        )
        Box(
            modifier = Modifier
                .size(31.dp)
                .subtlePressScale(pressedScale = 0.90f)
                .clip(RoundedCornerShape(AppMenuTheme.ControlButtonRadius))
                .background(AppMenuTheme.ControlButtonBackground)
                .clickable(onClick = onIncrement),
            contentAlignment = Alignment.Center,
        ) {
            Text("+", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = AppMenuTheme.PrimaryText)
        }
    }
}

@Composable
fun AppMenuDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(
        color = AppMenuTheme.DividerColor,
        modifier = modifier,
    )
}

@Composable
fun AppDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        containerColor = AppMenuTheme.CardBackground,
        shape = RoundedCornerShape(AppMenuTheme.CardRadius),
        modifier = modifier,
        content = content,
    )
}

@Composable
fun AppDropdownMenuItem(
    text: String,
    icon: ImageVector? = null,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        text = { Text(text, color = AppMenuTheme.PrimaryText, fontSize = 14.sp, fontWeight = FontWeight.Medium) },
        leadingIcon = icon?.let {
            { Icon(it, contentDescription = null, tint = AppMenuTheme.PrimaryText, modifier = Modifier.size(20.dp)) }
        },
        onClick = onClick,
    )
}
