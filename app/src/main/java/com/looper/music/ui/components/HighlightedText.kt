package com.looper.music.ui.components

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow

/**
 * Renders [text] on one line with every case-insensitive occurrence of [query] styled in
 * [highlightStyle] and the rest in [baseStyle].
 */
@Composable
fun HighlightedText(
    text: String,
    query: String,
    baseStyle: TextStyle,
    highlightStyle: SpanStyle,
    modifier: Modifier = Modifier,
) {
    if (query.isEmpty()) {
        Text(
            text = text,
            style = baseStyle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = modifier,
        )
        return
    }

    val lowerText = text.lowercase()
    val lowerQuery = query.lowercase()
    if (!lowerText.contains(lowerQuery)) {
        Text(
            text = text,
            style = baseStyle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = modifier,
        )
        return
    }

    val annotated = buildAnnotatedString {
        var start = 0
        while (true) {
            val match = lowerText.indexOf(lowerQuery, start)
            if (match < 0) break
            if (match > start) {
                append(text.substring(start, match))
            }
            pushStyle(highlightStyle)
            append(text.substring(match, match + query.length))
            pop()
            start = match + query.length
        }
        if (start < text.length) {
            append(text.substring(start))
        }
    }

    Text(
        text = annotated,
        style = baseStyle,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}
