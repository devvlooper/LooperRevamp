package com.looper.music.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.looper.music.R
import com.looper.music.core.theme.AppColors
import com.looper.music.core.theme.AppCurves
import com.looper.music.core.theme.AppDurations
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Floating jump-to-top / jump-to-end button shown briefly during fast scrolling (`1400ms` auto-hide),
 * matching `collection_scroll_to_end.dart`.
 */
@Composable
fun CollectionScrollToEnd(
    listState: LazyListState,
    itemCount: Int,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    var visible by remember { mutableStateOf(false) }
    val isScrolling = listState.isScrollInProgress

    val nearEnd by remember(listState, itemCount) {
        derivedStateOf {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            itemCount > 0 && lastVisible >= (itemCount - 2).coerceAtLeast(0)
        }
    }

    LaunchedEffect(isScrolling) {
        if (isScrolling && itemCount > 10) {
            visible = true
        } else if (visible) {
            delay(1400L)
            visible = false
        }
    }

    val label = stringResource(if (nearEnd) R.string.scrollToTop else R.string.scrollToEnd)

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(AppDurations.short3, easing = AppCurves.standard)),
        exit = fadeOut(tween(AppDurations.short3, easing = AppCurves.standard)),
        modifier = modifier,
    ) {
        OutlinedButton(
            onClick = {
                scope.launch {
                    val target = if (nearEnd) 0 else (itemCount - 1).coerceAtLeast(0)
                    listState.animateScrollToItem(target)
                }
            },
            shape = CircleShape,
            contentPadding = PaddingValues(10.dp),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = AppColors.Grey18,
                contentColor = Color.White.copy(alpha = 0.5f),
            ),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
            modifier = Modifier
                .size(40.dp)
                .semantics { contentDescription = label },
        ) {
            Icon(
                imageVector = if (nearEnd) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                contentDescription = label,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
