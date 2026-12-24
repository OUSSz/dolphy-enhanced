package com.droid.dolphy

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

/**
 * Picker shown when a shortcut widget is placed, and again whenever the user
 * taps the pencil on the widget or the launcher's Reconfigure action.
 * Picking a module saves it for this widget id, refreshes the widget and
 * finishes; backing out of a fresh placement cancels it (the system removes
 * the widget), backing out of a reconfigure leaves the old choice alone.
 */
class ShortcutWidgetConfigureActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocale.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val appWidgetId = intent.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        )
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        // Backing out without picking cancels the placement.
        setResult(
            RESULT_CANCELED,
            Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        )

        val settingsPrefs = getSharedPreferences("DolphyPrefs", Context.MODE_PRIVATE)
        val accentColor = Color(settingsPrefs.getInt("accent_color", 0xFFFF9800.toInt()))
        val isAdaptiveColor = settingsPrefs.getBoolean("is_adaptive_color", true)
        val flipperFontEnabled = settingsPrefs.getBoolean("flipper_font_enabled", true)
        val flipperFontScale = settingsPrefs.getFloat("flipper_font_scale", 1.08f)
        val uiScale = settingsPrefs.getFloat("ui_scale", 1f).coerceIn(0.8f, 1.2f)
        val performanceModeEnabled = settingsPrefs.getBoolean("performance_mode_enabled", false)
        val animatedBackgroundEnabled =
            settingsPrefs.getBoolean("animated_background_enabled", false) && !performanceModeEnabled
        val expressiveEnabled =
            settingsPrefs.getBoolean("md3_expressive", false) && !performanceModeEnabled
        val themeMode = settingsPrefs.getInt("theme_mode", 0)
        val isDarkTheme = when (themeMode) {
            1 -> true
            2 -> false
            else -> (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
        }

        setContent {
            DolphyTheme(
                darkTheme = isDarkTheme,
                accentColor = accentColor,
                isAdaptiveColor = isAdaptiveColor,
                useFlipperFont = flipperFontEnabled,
                flipperFontScale = flipperFontScale,
                uiScale = uiScale,
                animatedBackgroundEnabled = animatedBackgroundEnabled,
                expressiveEnabled = expressiveEnabled
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    var selectedRoute by remember {
                        mutableStateOf(ShortcutWidgetStore.loadRoute(this, appWidgetId))
                    }
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, top = 8.dp, end = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.shortcut_widget_configure_title),
                                style = MaterialTheme.typography.titleLarge,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { finish() }) {
                                Text(text = stringResource(android.R.string.cancel))
                            }
                        }
                        Text(
                            text = stringResource(R.string.shortcut_widget_configure_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp)
                        )
                        LazyColumn(modifier = Modifier.fillMaxSize()) {
                            ShortcutWidgetTargets.grouped().forEach { (section, targets) ->
                                item(key = "section_${section.name}") {
                                    Text(
                                        text = stringResource(section.titleRes),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(
                                            start = 16.dp,
                                            top = 16.dp,
                                            end = 16.dp,
                                            bottom = 4.dp
                                        )
                                    )
                                }
                                items(targets, key = { it.route }) { target ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                if (ShortcutWidgetStore.saveRoute(
                                                        this@ShortcutWidgetConfigureActivity,
                                                        appWidgetId,
                                                        target.route
                                                    )
                                                ) {
                                                    selectedRoute = target.route
                                                    ShortcutWidgetProvider.updateAll(
                                                        this@ShortcutWidgetConfigureActivity
                                                    )
                                                    setResult(
                                                        RESULT_OK,
                                                        Intent().putExtra(
                                                            AppWidgetManager.EXTRA_APPWIDGET_ID,
                                                            appWidgetId
                                                        )
                                                    )
                                                    finish()
                                                }
                                            }
                                            .padding(horizontal = 16.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = stringResource(target.titleRes),
                                                style = MaterialTheme.typography.bodyLarge
                                            )
                                            Text(
                                                text = stringResource(target.descRes),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        RadioButton(
                                            selected = selectedRoute == target.route,
                                            onClick = null
                                        )
                                    }
                                }
                            }
                            item { Spacer(modifier = Modifier.height(16.dp)) }
                        }
                    }
                }
            }
        }
    }
}
