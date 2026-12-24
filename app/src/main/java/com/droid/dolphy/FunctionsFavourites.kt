package com.droid.dolphy

/**
 * Pure list logic for the Functions screen favourites and recent sections.
 *
 * Kept free of Android dependencies so it is unit-testable on the JVM
 * (see FunctionsFavouritesTest). [SpamViewModel] owns the persistence:
 * both lists are stored in SharedPreferences as one comma-joined string,
 * following the existing `pinned_card_routes_list` pattern.
 *
 * A "route" identifies a tool (see [FunctionDestination.route]); plugin
 * cards use `plugin/<pluginId>/<screenId>`, so favourites and recent
 * survive a plugin being reloaded, and silently drop out of the sections
 * when the route no longer exists.
 */
object FunctionsFavourites {

    /** How many last-used tools the Recent section keeps. */
    const val MAX_RECENT = 8

    /** Serialises a route list for SharedPreferences (comma-joined). */
    fun serialiseRoutes(routes: List<String>): String = routes.joinToString(",")

    /** Parses a stored comma-joined route list; tolerates blank/legacy values. */
    fun parseStoredRoutes(raw: String?): List<String> =
        raw?.split(",")?.map { it.trim() }?.filter { it.isNotBlank() } ?: emptyList()

    /**
     * Toggles a route in the favourites list. Adding appends at the end, so
     * favourites render in the order they were starred; removing keeps the
     * order of the rest.
     */
    fun toggleFavourite(favourites: List<String>, route: String): List<String> {
        val current = favourites.toMutableList()
        if (current.contains(route)) current.remove(route) else current.add(route)
        return current
    }

    /**
     * Records a use of [route]: it moves to the front of the recent list
     * (most recent first), duplicates are removed, and the list is capped
     * at [maxSize].
     */
    fun addRecent(recent: List<String>, route: String, maxSize: Int = MAX_RECENT): List<String> {
        val updated = (listOf(route) + recent.filter { it != route })
        return updated.take(maxSize.coerceAtLeast(1))
    }
}
