package com.droid.dolphy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests for [ThemePresets], the pure logic behind per-section accents and
 * saved theme presets. Persistence (SharedPreferences read/write in
 * [SpamViewModel]) is not covered here — it needs a real Context — only the
 * transformations the ViewModel delegates to.
 */
class ThemePresetsTest {

    // ------------------------------------------------------------------
    // Built-in presets
    // ------------------------------------------------------------------

    @Test
    fun `built-ins are valid and unique`() {
        assertTrue(ThemePresets.BUILT_IN.size >= 3)
        assertEquals(
            ThemePresets.BUILT_IN.size,
            ThemePresets.BUILT_IN.map { it.id }.toSet().size
        )
        assertEquals(
            ThemePresets.BUILT_IN.size,
            ThemePresets.BUILT_IN.map { it.name }.toSet().size
        )
        for (preset in ThemePresets.BUILT_IN) {
            assertTrue(preset.builtIn)
            assertTrue(ThemePresets.validate(preset))
        }
    }

    @Test
    fun `built-ins cover every section`() {
        val keys = ThemeSection.values().map { it.key }.toSet()
        for (preset in ThemePresets.BUILT_IN) {
            assertEquals(keys, preset.sectionAccents.keys)
        }
    }

    // ------------------------------------------------------------------
    // Validation
    // ------------------------------------------------------------------

    @Test
    fun `validate rejects a blank name`() {
        val preset = ThemePreset("id", "   ", globalAccentArgb = 0xFFFF6600.toInt())
        assertFalse(ThemePresets.validate(preset))
    }

    @Test
    fun `validate rejects an overlong name`() {
        val preset = ThemePreset("id", "x".repeat(ThemePresets.MAX_NAME_LENGTH + 1), globalAccentArgb = 0xFFFF6600.toInt())
        assertFalse(ThemePresets.validate(preset))
    }

    @Test
    fun `validate rejects a transparent global accent`() {
        val preset = ThemePreset("id", "Test", globalAccentArgb = 0x00FF6600)
        assertFalse(ThemePresets.validate(preset))
    }

    @Test
    fun `validate rejects an unknown section key`() {
        val preset = ThemePreset(
            "id", "Test",
            globalAccentArgb = 0xFFFF6600.toInt(),
            sectionAccents = mapOf("nope" to 0xFFFF6600.toInt())
        )
        assertFalse(ThemePresets.validate(preset))
    }

    @Test
    fun `validate rejects a transparent section accent`() {
        val preset = ThemePreset(
            "id", "Test",
            globalAccentArgb = 0xFFFF6600.toInt(),
            sectionAccents = mapOf("nfc" to 0x0018FFFF)
        )
        assertFalse(ThemePresets.validate(preset))
    }

    // ------------------------------------------------------------------
    // JSON round-trip (also the export/import format)
    // ------------------------------------------------------------------

    @Test
    fun `encode then decode returns the same preset`() {
        val preset = ThemePreset(
            id = "custom-1",
            name = "My theme",
            globalAccentArgb = 0xFF123456.toInt(),
            sectionAccents = mapOf("nfc" to 0xFF18FFFF.toInt(), "infrared" to 0xFFFF5252.toInt())
        )
        assertEquals(preset, ThemePresets.decode(ThemePresets.encode(preset)))
    }

    @Test
    fun `decode returns null for malformed JSON`() {
        assertNull(ThemePresets.decode("not json"))
        assertNull(ThemePresets.decode(""))
        assertNull(ThemePresets.decode(null))
    }

    @Test
    fun `decode returns null for a preset that fails validation`() {
        assertNull(ThemePresets.decode("""{"id":"x","name":"","globalAccentArgb":-16711936}"""))
        assertNull(ThemePresets.decode("""{"id":"x","name":"Test","globalAccentArgb":-16711936,"sectionAccents":{"nope":-16711936}}"""))
    }

    @Test
    fun `decode tolerates unknown future fields`() {
        val decoded = ThemePresets.decode(
            """{"id":"x","name":"Test","globalAccentArgb":-16711936,"futureField":true}"""
        )
        assertNotNull(decoded)
        assertEquals("Test", decoded!!.name)
    }

    @Test
    fun `list round-trip keeps customs and drops built-ins and invalid entries`() {
        val customs = listOf(
            ThemePreset("c1", "One", globalAccentArgb = 0xFFFF6600.toInt()),
            ThemePreset("c2", "Two", globalAccentArgb = 0xFF00B0FF.toInt())
        )
        val stored = ThemePresets.encodeList(
            customs + ThemePreset("b1", "Built", builtIn = true, globalAccentArgb = 0xFFFF6600.toInt())
        )
        assertEquals(customs, ThemePresets.decodeList(stored))
        assertEquals(emptyList<ThemePreset>(), ThemePresets.decodeList("garbage"))
        assertEquals(emptyList<ThemePreset>(), ThemePresets.decodeList(null))
    }

    @Test
    fun `section accents round-trip drops unknown sections and transparent colours`() {
        val stored = ThemePresets.encodeSectionAccents(
            mapOf("nfc" to 0xFF18FFFF.toInt(), "nope" to 0xFFFF6600.toInt(), "infrared" to 0x0018FFFF)
        )
        assertEquals(mapOf("nfc" to 0xFF18FFFF.toInt()), ThemePresets.decodeSectionAccents(stored))
        assertEquals(emptyMap<String, Int>(), ThemePresets.decodeSectionAccents(null))
    }

    // ------------------------------------------------------------------
    // Section accent resolution
    // ------------------------------------------------------------------

    @Test
    fun `resolveSectionAccent prefers the override and falls back to global`() {
        val global = 0xFFFF6600.toInt()
        val overrides = mapOf("nfc" to 0xFF18FFFF.toInt())
        assertEquals(0xFF18FFFF.toInt(), ThemePresets.resolveSectionAccent(ThemeSection.NFC, overrides, global))
        assertEquals(global, ThemePresets.resolveSectionAccent(ThemeSection.BLUETOOTH, overrides, global))
        assertEquals(global, ThemePresets.resolveSectionAccent(ThemeSection.NFC, emptyMap(), global))
    }

    @Test
    fun `resolveSectionAccent ignores a transparent override`() {
        assertEquals(
            0xFFFF6600.toInt(),
            ThemePresets.resolveSectionAccent(
                ThemeSection.NFC,
                mapOf("nfc" to 0x0018FFFF),
                0xFFFF6600.toInt()
            )
        )
    }

    // ------------------------------------------------------------------
    // Route -> section mapping
    // ------------------------------------------------------------------

    @Test
    fun `themeSectionForRoute maps the known routes`() {
        assertEquals(ThemeSection.BLUETOOTH, themeSectionForRoute("bluetooth"))
        assertEquals(ThemeSection.BLUETOOTH, themeSectionForRoute("ble_spam_screen"))
        assertEquals(ThemeSection.BLUETOOTH, themeSectionForRoute("ble_section/ios"))
        assertEquals(ThemeSection.BLUETOOTH, themeSectionForRoute("other/bluetooth_jammer"))
        assertEquals(ThemeSection.BLUETOOTH, themeSectionForRoute("other/audio_scanner"))
        assertEquals(ThemeSection.BLUETOOTH, themeSectionForRoute("other/dolphy_chat_global"))
        assertEquals(ThemeSection.INFRARED, themeSectionForRoute("other/ir_flipper_home"))
        assertEquals(ThemeSection.INFRARED, themeSectionForRoute("ir_storm"))
        assertEquals(ThemeSection.INFRARED, themeSectionForRoute("other/universal_remotes_home"))
        assertEquals(ThemeSection.NFC, themeSectionForRoute("other/nfc_tools"))
        assertEquals(ThemeSection.NFC, themeSectionForRoute("nfc_write_menu"))
        assertEquals(ThemeSection.NFC, themeSectionForRoute("other/card_database"))
        assertEquals(ThemeSection.NETWORK, themeSectionForRoute("other/network_diagnostic_hub"))
        assertEquals(ThemeSection.NETWORK, themeSectionForRoute("lan_scanner"))
        assertEquals(ThemeSection.NETWORK, themeSectionForRoute("other/smarttv_cast"))
        assertEquals(ThemeSection.NETWORK, themeSectionForRoute("other/my_cam"))
        assertEquals(ThemeSection.OTHER, themeSectionForRoute("other/qr_tools"))
        assertEquals(ThemeSection.OTHER, themeSectionForRoute("other"))
        assertEquals(ThemeSection.OTHER, themeSectionForRoute("settings"))
        assertEquals(ThemeSection.PLUGINS, themeSectionForRoute("plugin_manager"))
        assertEquals(ThemeSection.PLUGINS, themeSectionForRoute("plugin/foo/bar"))
    }

    @Test
    fun `themeSectionForRoute falls back to Other for unknown routes`() {
        assertEquals(ThemeSection.OTHER, themeSectionForRoute(null))
        assertEquals(ThemeSection.OTHER, themeSectionForRoute(""))
        assertEquals(ThemeSection.OTHER, themeSectionForRoute("some/future_route"))
    }

    // ------------------------------------------------------------------
    // Unique names
    // ------------------------------------------------------------------

    @Test
    fun `uniqueName keeps a free name and numbers collisions`() {
        assertEquals("Mine", ThemePresets.uniqueName("Mine", listOf("Other")))
        assertEquals("Mine (2)", ThemePresets.uniqueName("Mine", listOf("Mine")))
        assertEquals("Mine (3)", ThemePresets.uniqueName("Mine", listOf("Mine", "Mine (2)")))
    }

    @Test
    fun `newId returns distinct ids`() {
        assertNotEquals(ThemePresets.newId(), ThemePresets.newId())
    }
}
