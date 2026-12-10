package com.looper.music.data.settings

/**
 * Row ordering helpers and metadata for Home screen sections.
 * Ported from `lib/features/settings/domain/home_order.dart`.
 */
object HomeOrder {
    /** Row ids that only show while online music is on. */
    val onlineHomeRowIds: List<String> = listOf(
        "online_feed",
        "online_artists",
        "online_more",
    )

    data class HomeRowInfo(
        val id: String,
        val title: String,
        val description: String,
    )

    /**
     * Puts the reordered visible rows back into the full saved order,
     * leaving hidden rows in their slots.
     */
    fun mergeHomeOrder(saved: List<String>, draft: List<String>): List<String> {
        val visible = draft.toSet()
        val next = draft.iterator()
        return saved.map { id ->
            if (id in visible && next.hasNext()) next.next() else id
        }
    }

    /**
     * Adds rows missing from a saved order: Quick picks first (the old Settings
     * sheet dropped it while it was pinned), then the online rows right after it.
     */
    fun withHomeRowIds(order: List<String>): List<String> {
        val out = if ("quick_picks" in order) {
            order.toMutableList()
        } else {
            mutableListOf("quick_picks").apply { addAll(order) }
        }
        val missing = onlineHomeRowIds.filter { it !in out }
        val insertIndex = out.indexOf("quick_picks") + 1
        out.addAll(insertIndex, missing)
        return out
    }

    /**
     * Title and description of a Home row, shared by Home's reorder mode
     * and the Settings reorder sheet.
     */
    fun homeRowInfo(id: String): HomeRowInfo = when (id) {
        "quick_picks" -> HomeRowInfo(
            id = id,
            title = "Quick Picks",
            description = "Your most played grid of songs",
        )
        "online_feed" -> HomeRowInfo(
            id = id,
            title = "Online picks",
            description = "Moods and the top online shelves",
        )
        "online_artists" -> HomeRowInfo(
            id = id,
            title = "Artists for you",
            description = "Online artists picked for your taste",
        )
        "online_more" -> HomeRowInfo(
            id = id,
            title = "More from online",
            description = "The rest of the online shelves",
        )
        "playlists" -> HomeRowInfo(
            id = id,
            title = "Playlists",
            description = "Your playlists, most recently played first",
        )
        "songs" -> HomeRowInfo(
            id = id,
            title = "Songs",
            description = "A list of your latest imports",
        )
        "albums" -> HomeRowInfo(
            id = id,
            title = "Albums",
            description = "Horizontal shelf of albums",
        )
        "artists" -> HomeRowInfo(
            id = id,
            title = "Artists",
            description = "Horizontal shelf of artists",
        )
        "genres" -> HomeRowInfo(
            id = id,
            title = "Genres",
            description = "Horizontal shelf of music genres",
        )
        "recent" -> HomeRowInfo(
            id = id,
            title = "Recent Played",
            description = "Horizontal shelf of recently played tracks",
        )
        else -> HomeRowInfo(id = id, title = id, description = "")
    }
}
