package com.droid.dolphy

import android.content.Context

/**
 * Per-widget shortcut choice, stored in the shared `DolphyPrefs` file next to
 * the other widget state. One key per widget id, so two widgets can point at
 * different modules and reconfiguring one never touches the other.
 */
object ShortcutWidgetStore {

    private const val PREFS = "DolphyPrefs"
    private const val KEY_PREFIX = "shortcut_widget_route_"

    fun keyFor(appWidgetId: Int): String = KEY_PREFIX + appWidgetId

    /** Stores [route]; unknown routes are refused so a stale id can never point at a dead screen. */
    fun saveRoute(context: Context, appWidgetId: Int, route: String): Boolean {
        if (ShortcutWidgetTargets.fromRoute(route) == null) return false
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(keyFor(appWidgetId), route)
            .apply()
        return true
    }

    /** The stored route for a widget, or null when it was never configured. */
    fun loadRoute(context: Context, appWidgetId: Int): String? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(keyFor(appWidgetId), null)

    /** The stored target for a widget, or null when it was never configured or points at a removed route. */
    fun loadTarget(context: Context, appWidgetId: Int): ShortcutTarget? =
        loadRoute(context, appWidgetId)?.let { ShortcutWidgetTargets.fromRoute(it) }

    fun clearRoute(context: Context, appWidgetId: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .remove(keyFor(appWidgetId))
            .apply()
    }
}
