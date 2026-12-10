package com.looper.music.core.theme

import androidx.compose.ui.geometry.Size

/**
 * How much horizontal room a window offers.
 */
enum class WindowClass {
    COMPACT,
    MEDIUM,
    EXPANDED,
}

/**
 * Window-shape checks shared by orientation-aware layouts.
 * Mirrors `lib/core/utils/responsive.dart`.
 */
object Responsive {
    /**
     * Below this window height (dp) the landscape layouts switch to compact metrics.
     * Phones in landscape (roughly 320-430dp tall) fall under it; tablets don't.
     */
    const val SHORT_HEIGHT = 480f
    const val shortHeight = SHORT_HEIGHT

    /** From this width (dp) the sidebar is shown beside the content. */
    const val MEDIUM_WIDTH = 800f
    const val mediumWidth = MEDIUM_WIDTH

    /** From this width (dp) there is room for extra panes. */
    const val EXPANDED_WIDTH = 1400f
    const val expandedWidth = EXPANDED_WIDTH

    fun isLandscape(size: Size): Boolean = size.width > size.height

    fun isLandscape(widthDp: Float, heightDp: Float): Boolean = widthDp > heightDp

    fun isShort(size: Size): Boolean = size.height < SHORT_HEIGHT

    fun isShort(heightDp: Float): Boolean = heightDp < SHORT_HEIGHT

    fun windowClass(widthDp: Float): WindowClass = when {
        widthDp < MEDIUM_WIDTH -> WindowClass.COMPACT
        widthDp < EXPANDED_WIDTH -> WindowClass.MEDIUM
        else -> WindowClass.EXPANDED
    }
}
