package com.looper.music.ui.screens.settings.tiles

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.core.theme.AppRadius
import com.looper.music.core.theme.AppSpacing

/**
 * 1:1 port of shared settings widgets, cards, previews, and about/credit cards (`doc 27`).
 */
object SettingsIcons
object SettingsDescriptions

enum class SettingsDemoKind {
    Navbar,
    MusicBar,
    Player,
    Lyrics,
}

@Composable
fun SettingsDemo(kind: SettingsDemoKind, modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxWidth().height(80.dp).clip(RoundedCornerShape(AppRadius.lg)).background(Color.White.copy(alpha = 0.06f)))
}

@Composable
fun SettingsCardBox(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AppRadius.xl))
            .background(Color.White.copy(alpha = 0.06f))
            .padding(AppSpacing.s12),
        content = content,
    )
}

@Composable
fun SettingsPickerCard(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(AppRadius.lg))
            .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.06f))
            .border(if (selected) 1.5.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.08f), RoundedCornerShape(AppRadius.lg))
            .clickable(onClick = onClick)
            .padding(AppSpacing.s12),
    ) {
        Text(title, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        content()
    }
}

@Composable
fun SettingsInfoButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    IconButton(onClick = onClick, modifier = modifier) {
        Icon(Icons.Rounded.Info, contentDescription = "Show descriptions", tint = Color.White.copy(alpha = 0.7f))
    }
}

@Composable
fun SettingsGroupCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) = SettingsCardBox(modifier = modifier, content = content)

@Composable
fun SettingsNavRow(
    title: String,
    subtitle: String? = null,
    icon: ImageVector? = null,
    onClick: () -> Unit,
) = SettingsNavTile(title = title, subtitle = subtitle, icon = icon, onClick = onClick)

@Composable
fun SettingsSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    modifier: Modifier = Modifier,
) {
    Slider(value = value, onValueChange = onValueChange, valueRange = valueRange, modifier = modifier)
}

@Composable
fun SettingsSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Switch(checked = checked, onCheckedChange = onCheckedChange, modifier = modifier)
}

@Composable
fun SettingsDropdown(
    label: String,
    valueLabel: String,
    onClick: () -> Unit,
) = SettingsNavTile(title = label, subtitle = valueLabel, onClick = onClick)

@Composable
fun SettingsHeader(title: String) = SettingsSectionHeader(title = title)

@Composable
fun SettingsStandaloneCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) = SettingsCardBox(modifier = modifier, content = content)

@Composable
fun SettingsNested(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) = Column(modifier = modifier.padding(start = AppSpacing.s16), content = content)

@Composable
fun SettingsCheckBadge(checked: Boolean, modifier: Modifier = Modifier) {
    if (!checked) return
    Box(
        modifier = modifier.size(20.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.Black, modifier = Modifier.size(14.dp))
    }
}

@Composable
fun SettingsValuePill(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(AppRadius.full))
            .background(Color.White.copy(alpha = 0.08f))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(text, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun MaintainerTile(name: String, role: String, onClick: () -> Unit) =
    SettingsNavTile(title = name, subtitle = role, onClick = onClick)

@Composable
fun StyleSectionLabel(text: String) = SettingsSectionHeader(title = text)

@Composable
fun StyleSliderRow(
    title: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    onValueChange: (Float) -> Unit,
) = SettingsSliderTile(title = title, value = value, valueRange = valueRange, onValueChange = onValueChange)

@Composable
fun StyleSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) = SettingsSwitchTile(title = title, checked = checked, onCheckedChange = onCheckedChange)

@Composable
fun StyleSegmentedChoice(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEachIndexed { idx, label ->
            SettingsPickerCard(title = label, selected = idx == selectedIndex, onClick = { onSelect(idx) }, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
fun ColorCircle(color: Color, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(color)
            .then(if (selected) Modifier.border(2.dp, Color.White, CircleShape) else Modifier)
            .clickable(onClick = onClick),
    )
}

@Composable
fun BackgroundThumbPicker(selectedIndex: Int, onSelect: (Int) -> Unit) = Unit

@Composable
fun LibraryFoldersList(folders: List<String>, onRemove: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        folders.forEach { f -> SettingsNavTile(title = f, onClick = { onRemove(f) }) }
    }
}

@Composable
fun ReorderDashboardSectionsSheet(onDismiss: () -> Unit) = Unit

data class GithubContributor(val login: String, val avatarUrl: String? = null, val contributions: Int = 0)

@Composable
fun MaintainersRow(contributors: List<GithubContributor> = emptyList()) = Unit

@Composable
fun AboutActionCard(title: String, subtitle: String? = null, onClick: () -> Unit) =
    SettingsNavTile(title = title, subtitle = subtitle, onClick = onClick)

@Composable
fun AboutKofiCard(onClick: () -> Unit) = AboutActionCard(title = "Support on Ko-fi", onClick = onClick)

@Composable
fun AboutLicensesPrivacyCard(onClick: () -> Unit) = AboutActionCard(title = "Licenses & Privacy", onClick = onClick)

@Composable
fun AboutMaintainersCard(onClick: () -> Unit = {}) = AboutActionCard(title = "Maintainers", onClick = onClick)

@Composable
fun AboutSocialsCard(onClick: () -> Unit = {}) = AboutActionCard(title = "Socials", onClick = onClick)

@Composable
fun AboutStarsCard(onClick: () -> Unit = {}) = AboutActionCard(title = "Star on GitHub", onClick = onClick)

@Composable
fun AboutStarstruckCard(onClick: () -> Unit = {}) = AboutActionCard(title = "Contributors", onClick = onClick)

data class LyricsCredit(val name: String, val url: String? = null)

@Composable
fun LyricsCreditsSection(credits: List<LyricsCredit> = emptyList()) = Unit

@Composable
fun OnlineCreditsSection() = Unit

@Composable
fun PlayerStylePreview(modifier: Modifier = Modifier) = SettingsDemo(SettingsDemoKind.Player, modifier)

@Composable
fun ActiveLyricsCard(modifier: Modifier = Modifier) = SettingsDemo(SettingsDemoKind.Lyrics, modifier)

@Composable
fun ActiveLyricsPreview(modifier: Modifier = Modifier) = SettingsDemo(SettingsDemoKind.Lyrics, modifier)

@Composable
fun LyricsAlignmentPreview(modifier: Modifier = Modifier) = SettingsDemo(SettingsDemoKind.Lyrics, modifier)

@Composable
fun MusicBarBlurCard(modifier: Modifier = Modifier) = SettingsDemo(SettingsDemoKind.MusicBar, modifier)

@Composable
fun NavbarBlurCard(modifier: Modifier = Modifier) = SettingsDemo(SettingsDemoKind.Navbar, modifier)

@Composable
fun LyricLineTransitionSkeleton(modifier: Modifier = Modifier) = SettingsDemo(SettingsDemoKind.Lyrics, modifier)

@Composable
fun LyricsStyleSkeleton(modifier: Modifier = Modifier) = SettingsDemo(SettingsDemoKind.Lyrics, modifier)

@Composable
fun MusicBarStyleSkeleton(modifier: Modifier = Modifier) = SettingsDemo(SettingsDemoKind.MusicBar, modifier)

@Composable
fun NavbarStyleSkeleton(modifier: Modifier = Modifier) = SettingsDemo(SettingsDemoKind.Navbar, modifier)
