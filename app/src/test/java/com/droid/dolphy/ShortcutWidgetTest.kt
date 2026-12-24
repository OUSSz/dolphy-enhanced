package com.droid.dolphy

import android.content.Context
import com.droid.dolphy.hid.HidKeyboardActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests for the configurable shortcut widget: the target list, the per-widget
 * choice store, and where a tap should launch. The provider itself needs a
 * real AppWidgetManager, so it is not covered here — only the logic it
 * delegates to.
 */
class ShortcutWidgetTest {

    // ------------------------------------------------------------------
    // ShortcutWidgetTargets
    // ------------------------------------------------------------------

    @Test
    fun `target routes are unique`() {
        val routes = ShortcutWidgetTargets.ALL.map { it.route }
        assertEquals(routes.size, routes.toSet().size)
    }

    @Test
    fun `every target has a title and a description resource`() {
        ShortcutWidgetTargets.ALL.forEach { target ->
            assertTrue("no titleRes for ${target.route}", target.titleRes != 0)
            assertTrue("no descRes for ${target.route}", target.descRes != 0)
        }
    }

    @Test
    fun `grouped covers every target exactly once`() {
        val grouped = ShortcutWidgetTargets.grouped().flatMap { it.second }
        assertEquals(
            ShortcutWidgetTargets.ALL.map { it.route }.toSet(),
            grouped.map { it.route }.toSet()
        )
    }

    @Test
    fun `fromRoute resolves a known route and null for an unknown one`() {
        assertEquals("ble_spam_screen", ShortcutWidgetTargets.fromRoute("ble_spam_screen")?.route)
        assertNull(ShortcutWidgetTargets.fromRoute("no_such_route"))
    }

    @Test
    fun `resolveLaunch opens MainActivity with the route for a normal module`() {
        val launch = ShortcutWidgetTargets.resolveLaunch("other/nfc_tools")
        assertEquals(MainActivity::class.java, launch.activityClass)
        assertEquals("other/nfc_tools", launch.navRoute)
    }

    @Test
    fun `resolveLaunch opens the HID activity directly`() {
        val launch = ShortcutWidgetTargets.resolveLaunch("hid")
        assertEquals(HidKeyboardActivity::class.java, launch.activityClass)
        assertNull(launch.navRoute)
    }

    // ------------------------------------------------------------------
    // ShortcutWidgetStore (FakeContext gives a real in-memory prefs file)
    // ------------------------------------------------------------------

    @Test
    fun `store returns null before anything is saved`() {
        val context = FakeContext()
        assertNull(ShortcutWidgetStore.loadRoute(context, 7))
        assertNull(ShortcutWidgetStore.loadTarget(context, 7))
    }

    @Test
    fun `store round-trips a route and its target`() {
        val context = FakeContext()
        assertTrue(ShortcutWidgetStore.saveRoute(context, 7, "other/nfc_tools"))
        assertEquals("other/nfc_tools", ShortcutWidgetStore.loadRoute(context, 7))
        assertEquals("other/nfc_tools", ShortcutWidgetStore.loadTarget(context, 7)?.route)
    }

    @Test
    fun `store keeps one choice per widget id`() {
        val context = FakeContext()
        ShortcutWidgetStore.saveRoute(context, 7, "other/nfc_tools")
        ShortcutWidgetStore.saveRoute(context, 8, "ble_spam_screen")
        assertEquals("other/nfc_tools", ShortcutWidgetStore.loadRoute(context, 7))
        assertEquals("ble_spam_screen", ShortcutWidgetStore.loadRoute(context, 8))
    }

    @Test
    fun `store refuses an unknown route and keeps the old choice`() {
        val context = FakeContext()
        ShortcutWidgetStore.saveRoute(context, 7, "other/nfc_tools")
        assertFalse(ShortcutWidgetStore.saveRoute(context, 7, "no_such_route"))
        assertEquals("other/nfc_tools", ShortcutWidgetStore.loadRoute(context, 7))
    }

    @Test
    fun `clearRoute removes only that widget's choice`() {
        val context = FakeContext()
        ShortcutWidgetStore.saveRoute(context, 7, "other/nfc_tools")
        ShortcutWidgetStore.saveRoute(context, 8, "ble_spam_screen")
        ShortcutWidgetStore.clearRoute(context, 7)
        assertNull(ShortcutWidgetStore.loadRoute(context, 7))
        assertEquals("ble_spam_screen", ShortcutWidgetStore.loadRoute(context, 8))
    }

    @Test
    fun `loadTarget returns null for a stored route that no longer exists`() {
        val context = FakeContext()
        context.getSharedPreferences("DolphyPrefs", Context.MODE_PRIVATE)
            .edit()
            .putString(ShortcutWidgetStore.keyFor(7), "removed_route")
            .apply()
        assertNull(ShortcutWidgetStore.loadTarget(context, 7))
    }
}
