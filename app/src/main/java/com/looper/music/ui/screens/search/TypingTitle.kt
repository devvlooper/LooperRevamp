package com.looper.music.ui.screens.search

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.core.theme.AppFonts
import kotlinx.coroutines.delay

@Composable
fun TypingTitle(
    prompts: List<String>,
    modifier: Modifier = Modifier,
) {
    val safePrompts = remember(prompts) {
        prompts.ifEmpty { listOf("Search songs", "Find artists", "Explore albums") }
    }
    var promptIndex by remember { mutableIntStateOf(0) }
    var visibleChars by remember { mutableIntStateOf(0) }
    var isErasing by remember { mutableStateOf(false) }

    val currentPrompt = safePrompts[promptIndex % safePrompts.size]

    LaunchedEffect(promptIndex, isErasing, visibleChars, safePrompts) {
        if (!isErasing) {
            if (visibleChars < currentPrompt.length) {
                delay(95L)
                visibleChars++
            } else {
                delay(3800L)
                isErasing = true
            }
        } else {
            if (visibleChars > 0) {
                delay(45L)
                visibleChars--
            } else {
                isErasing = false
                promptIndex = (promptIndex + 1) % safePrompts.size
            }
        }
    }

    val blinkTransition = rememberInfiniteTransition(label = "caretBlink")
    val caretAlpha by blinkTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(520),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "caretAlpha",
    )

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = currentPrompt.take(visibleChars),
            fontFamily = AppFonts.family(AppFonts.STACK_SANS_TEXT),
            fontWeight = FontWeight.Bold,
            fontSize = 30.sp,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.width(3.dp))
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(28.dp)
                .alpha(caretAlpha)
                .clip(RoundedCornerShape(1.5.dp))
                .background(MaterialTheme.colorScheme.primary),
        )
    }
}
