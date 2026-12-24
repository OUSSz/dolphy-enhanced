package com.droid.dolphy

import androidx.annotation.StringRes
import com.droid.dolphy.hid.HidKeyboardActivity

/**
 * The modules a shortcut widget can open.
 *
 * This is the widget's own copy of the built-in destinations from
 * [functionDestinationSections]: the widget provider runs outside Compose and
 * needs a plain list, and the list is small enough to keep in sync by hand.
 * Plugin destinations are deliberately excluded — a plugin screen can be
 * uninstalled while the widget still points at it.
 *
 * Titles and descriptions reuse the same string resources as the Functions
 * grid, except the two entries the grid still hardcodes in English
 * ("Dolphy Chat", "Bluetooth Jammer"), which get widget-specific keys.
 */
data class ShortcutTarget(
    val route: String,
    @StringRes val titleRes: Int,
    @StringRes val descRes: Int,
    val section: ShortcutSection,
)

enum class ShortcutSection(@StringRes val titleRes: Int) {
    INFRARED(R.string.shortcut_widget_section_infrared),
    BLUETOOTH(R.string.shortcut_widget_section_bluetooth),
    OTHER(R.string.shortcut_widget_section_other),
}

/** Which activity a widget tap should open for a route. Pure data so unit tests can assert it. */
data class WidgetLaunch(
    val activityClass: Class<*>,
    /** Nav route for [MainActivity], or null when the activity itself is the destination. */
    val navRoute: String?,
)

object ShortcutWidgetTargets {

    val ALL: List<ShortcutTarget> = listOf(
        // Infrared
        ShortcutTarget("other/ir_flipper_home", R.string.ir_flipper_remotes, R.string.other_ir_flipper_desc, ShortcutSection.INFRARED),
        ShortcutTarget("other/ir_storm", R.string.ir_storm, R.string.other_ir_storm_desc, ShortcutSection.INFRARED),
        ShortcutTarget("other/ir_jammer", R.string.ir_jammer, R.string.other_ir_jammer_desc, ShortcutSection.INFRARED),
        ShortcutTarget("other/universal_remotes_home", R.string.ir_universal_remotes, R.string.other_ir_universal_desc, ShortcutSection.INFRARED),
        // Bluetooth
        ShortcutTarget("ble_spam_screen", R.string.ble_spam_title, R.string.ble_spam_desc, ShortcutSection.BLUETOOTH),
        ShortcutTarget("bond_spam_screen", R.string.bond_spam_title, R.string.bond_spam_desc, ShortcutSection.BLUETOOTH),
        ShortcutTarget("other/audio_scanner", R.string.audio_scanner_title, R.string.audio_scanner_desc, ShortcutSection.BLUETOOTH),
        ShortcutTarget("other/scooter_hack", R.string.scooter_hack_title, R.string.scooter_hack_card_desc, ShortcutSection.BLUETOOTH),
        ShortcutTarget("other/nrf_scanner", R.string.nrf_scanner_title, R.string.nrf_scanner_description, ShortcutSection.BLUETOOTH),
        ShortcutTarget("other/dolphy_chat_global", R.string.shortcut_widget_dolphy_chat_title, R.string.other_dolphy_chat_desc, ShortcutSection.BLUETOOTH),
        ShortcutTarget("hid", R.string.other_hid, R.string.other_hid_desc, ShortcutSection.BLUETOOTH),
        ShortcutTarget("other/bluetooth_jammer", R.string.shortcut_widget_bluetooth_jammer_title, R.string.shortcut_widget_bluetooth_jammer_desc, ShortcutSection.BLUETOOTH),
        // Other
        ShortcutTarget("other/nfc_tools", R.string.other_nfc, R.string.other_nfc_desc, ShortcutSection.OTHER),
        ShortcutTarget("other/card_database", R.string.card_db_title, R.string.card_db_desc, ShortcutSection.OTHER),
        ShortcutTarget("other/ai_module", R.string.ai_title, R.string.ai_intro, ShortcutSection.OTHER),
        ShortcutTarget("other/qr_tools", R.string.other_qr_tools, R.string.other_qr_tools_desc, ShortcutSection.OTHER),
        ShortcutTarget("other/network_diagnostic_hub", R.string.network_hub_title, R.string.network_hub_card_description, ShortcutSection.OTHER),
        ShortcutTarget("other/smarttv_cast", R.string.smarttv_cast_title, R.string.smarttv_cast_card_description, ShortcutSection.OTHER),
        ShortcutTarget("other/lan_scanner", R.string.lan_tools_title, R.string.lan_tools_subtitle, ShortcutSection.OTHER),
        ShortcutTarget("plugin_manager", R.string.plugin_manager_title, R.string.plugin_manager_short_desc, ShortcutSection.OTHER),
    )

    fun fromRoute(route: String): ShortcutTarget? = ALL.firstOrNull { it.route == route }

    /** Targets grouped by section, in picker order. */
    fun grouped(): List<Pair<ShortcutSection, List<ShortcutTarget>>> =
        ShortcutSection.values().mapNotNull { section ->
            val targets = ALL.filter { it.section == section }
            if (targets.isEmpty()) null else section to targets
        }

    /**
     * Where a tap on a widget pointing at [route] should go. The HID keyboard
     * is its own activity, not a nav destination, so it gets a direct launch;
     * every other target opens [MainActivity] with the route as its
     * [MainActivity.EXTRA_NAV_ROUTE] extra.
     */
    fun resolveLaunch(route: String): WidgetLaunch =
        if (route == "hid") {
            WidgetLaunch(HidKeyboardActivity::class.java, null)
        } else {
            WidgetLaunch(MainActivity::class.java, route)
        }
}
