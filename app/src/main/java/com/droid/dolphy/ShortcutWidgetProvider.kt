package com.droid.dolphy

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

/**
 * Home-screen shortcut widget: one tap opens the module the user picked for
 * this widget. The choice is made in [ShortcutWidgetConfigureActivity] when
 * the widget is placed, and can be changed afterwards from the pencil button
 * on the widget itself (or the launcher's Reconfigure action on Android 12+).
 *
 * Unlike [BleSpamWidgetProvider] this widget opens a screen instead of
 * toggling anything, so a widget that was never configured (or whose target
 * was removed) shows a prompt and opens the picker instead of doing nothing.
 */
class ShortcutWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { id -> updateWidget(context, appWidgetManager, id) }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        appWidgetIds.forEach { id -> ShortcutWidgetStore.clearRoute(context, id) }
    }

    companion object {
        private const val PREFS = "DolphyPrefs"

        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(
                android.content.ComponentName(context, ShortcutWidgetProvider::class.java)
            )
            ids.forEach { id -> updateWidget(context, manager, id) }
        }

        fun updateWidget(context: Context, manager: AppWidgetManager, appWidgetId: Int) {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val accentColor = prefs.getInt("accent_color", 0xFFF98022.toInt())
            val target = ShortcutWidgetStore.loadTarget(context, appWidgetId)

            val views = RemoteViews(context.packageName, R.layout.shortcut_widget)
            if (target == null) {
                views.setTextViewText(R.id.widget_shortcut_title, context.getString(R.string.shortcut_widget_not_configured))
                views.setTextViewText(R.id.widget_shortcut_desc, context.getString(R.string.shortcut_widget_not_configured_hint))
                views.setOnClickPendingIntent(
                    R.id.widget_shortcut_root,
                    buildConfigurePendingIntent(context, appWidgetId)
                )
            } else {
                views.setTextViewText(R.id.widget_shortcut_title, context.getString(target.titleRes))
                views.setTextViewText(R.id.widget_shortcut_desc, context.getString(target.descRes))
                views.setOnClickPendingIntent(
                    R.id.widget_shortcut_root,
                    buildOpenPendingIntent(context, appWidgetId, target.route)
                )
            }
            views.setTextColor(R.id.widget_shortcut_title, accentColor)
            views.setOnClickPendingIntent(
                R.id.widget_shortcut_edit,
                buildConfigurePendingIntent(context, appWidgetId)
            )

            manager.updateAppWidget(appWidgetId, views)
        }

        private fun buildOpenPendingIntent(context: Context, widgetId: Int, route: String): PendingIntent {
            val launch = ShortcutWidgetTargets.resolveLaunch(route)
            val intent = Intent(context, launch.activityClass).apply {
                launch.navRoute?.let { putExtra(MainActivity.EXTRA_NAV_ROUTE, it) }
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            return PendingIntent.getActivity(
                context,
                widgetId * 10 + 1,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        private fun buildConfigurePendingIntent(context: Context, widgetId: Int): PendingIntent {
            val intent = Intent(context, ShortcutWidgetConfigureActivity::class.java).apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            return PendingIntent.getActivity(
                context,
                widgetId * 10 + 2,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }
}
