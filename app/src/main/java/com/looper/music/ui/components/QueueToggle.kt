package com.looper.music.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.looper.music.R
import com.looper.music.platform.TouchHaptics

/**
 * List row track-number slot that turns into an add/remove-from-queue toggle while another
 * song is playing.
 */
@Composable
fun QueueToggle(
    queued: Boolean?,
    isCurrent: Boolean,
    width: Dp,
    height: Dp,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    alignment: Alignment = Alignment.Center,
    enabled: Boolean = true,
    number: @Composable () -> Unit,
) {
    if (!enabled || queued == null || isCurrent) {
        Box(
            modifier = modifier.size(width, height),
            contentAlignment = alignment,
        ) {
            number()
        }
        return
    }

    val view = LocalView.current
    val label = stringResource(if (queued) R.string.removeFromQueue else R.string.addToQueue)
    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .size(width, height)
            .semantics { contentDescription = label }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = {
                    TouchHaptics.light(view)
                    onToggle()
                },
            ),
        contentAlignment = alignment,
    ) {
        QueueAddIcon(
            queued = queued,
            size = 18.dp,
            color = if (queued) Color.White else Color.White.copy(alpha = 0.5f),
        )
    }
}
