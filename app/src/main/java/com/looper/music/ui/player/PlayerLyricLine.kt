package com.looper.music.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.core.theme.AppCurves
import com.looper.music.core.theme.AppFonts

/**
 * 1:1 port of `PlayerLyricLine` (`lib/ui/android/player/expanded/player_lyric_line.dart`).
 */
@Composable
fun PlayerLyricLine(
    line: String?,
    accentColor: Color,
    useAccent: Boolean = true,
    onTap: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    if (line.isNullOrBlank()) return
    val assets = LocalContext.current.assets
    val textColor = if (useAccent) accentColor else Color.White

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onTap)
            .padding(horizontal = 20.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = line,
            transitionSpec = {
                fadeIn(tween(240, easing = AppCurves.standard))
                    .togetherWith(fadeOut(tween(180, easing = AppCurves.standard)))
            },
            label = "playerLyricLine",
        ) { currentLine ->
            Text(
                text = currentLine,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                style = AppFonts.familyStyle(
                    assets = assets,
                    familyName = AppFonts.JOST,
                    color = textColor,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
        }
    }
}

/**
 * 1:1 port of `PlayerLyricLineLanding` (`lib/ui/android/player/expanded/player_lyric_line.dart`).
 */
@Composable
fun PlayerLyricLineLanding(
    line: String?,
    accentColor: Color,
    useAccent: Boolean = true,
    onTap: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    PlayerLyricLine(
        line = line,
        accentColor = accentColor,
        useAccent = useAccent,
        onTap = onTap,
        modifier = modifier,
    )
}
