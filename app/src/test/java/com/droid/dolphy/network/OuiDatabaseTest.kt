package com.droid.dolphy.network

import com.droid.dolphy.FakeContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * Tests for [OuiDatabase]: resolving a discovered BLE device's
 * manufacturer from the OUI (first three octets) of its MAC address.
 *
 * The bundled table is checked straight from the repository (the
 * [FakeContext] used by JVM tests has no assets), following the
 * `WordlistPacksTest` pattern: Gradle runs unit tests with the module
 * directory as the working directory, so `src/main/assets/...` resolves;
 * if the layout ever changes, the test assumes the table away instead of
 * failing on a path that moved. The lookup itself is tested against a
 * hand-built table through the pure [OuiDatabase.vendorIn], and the
 * no-assets branch is tested through [FakeContext].
 */
class OuiDatabaseTest {

    @Serializable
    private data class OuiFile(val version: Int = 1, val ouis: Map<String, String> = emptyMap())

    private val json = Json { ignoreUnknownKeys = true }

    private val prefixPattern = Regex("^[0-9A-F]{2}(:[0-9A-F]{2}){2}$")

    private fun tableFile(): File {
        val candidates = listOf(
            File("src/main/assets/oui/manufacturers.json"),
            File("app/src/main/assets/oui/manufacturers.json"),
        )
        val found = candidates.firstOrNull { it.exists() }
        assumeTrue("OUI table not found from the test working directory", found != null)
        return found!!
    }

    private fun bundledTable(): Map<String, String> =
        json.decodeFromString<OuiFile>(tableFile().readText(Charsets.UTF_8)).ouis

    @Test
    fun `the bundled table is a versioned map of well-formed OUI prefixes`() {
        val file = json.decodeFromString<OuiFile>(tableFile().readText(Charsets.UTF_8))
        assertEquals(1, file.version)
        assertTrue("expected a curated table of common vendors", file.ouis.size >= 300)
        file.ouis.forEach { (prefix, vendor) ->
            assertTrue("malformed OUI prefix: $prefix", prefixPattern.matches(prefix))
            assertTrue("blank vendor for $prefix", vendor.isNotBlank())
        }
    }

    @Test
    fun `the bundled table resolves vendors seen in real BLE scans`() {
        val table = bundledTable()
        assertEquals("Apple", table["00:03:93"])
        assertEquals("Samsung", table["00:00:F0"])
        assertEquals("Espressif", table["24:0A:C4"])
    }

    @Test
    fun `prefixOf normalises an address to its first three octets`() {
        assertEquals("00:03:93", OuiDatabase.prefixOf("00:03:93:AA:BB:CC"))
        assertEquals("00:03:93", OuiDatabase.prefixOf("00:03:93:aa:bb:cc"))
        assertEquals("00:03:93", OuiDatabase.prefixOf("  00:03:93:AA:BB:CC  "))
    }

    @Test
    fun `prefixOf rejects addresses with no usable prefix`() {
        assertNull(OuiDatabase.prefixOf(null))
        assertNull(OuiDatabase.prefixOf(""))
        assertNull(OuiDatabase.prefixOf("   "))
        assertNull(OuiDatabase.prefixOf("00:11"))
        assertNull(OuiDatabase.prefixOf("00:03"))
    }

    @Test
    fun `vendorIn resolves a known prefix and is case-insensitive`() {
        val table = mapOf("00:03:93" to "Apple", "24:0A:C4" to "Espressif")
        assertEquals("Apple", OuiDatabase.vendorIn(table, "00:03:93:AA:BB:CC"))
        assertEquals("Espressif", OuiDatabase.vendorIn(table, "24:0a:c4:11:22:33"))
    }

    @Test
    fun `vendorIn returns null for unknown prefixes and unusable addresses`() {
        val table = mapOf("00:03:93" to "Apple")
        assertNull(OuiDatabase.vendorIn(table, "AA:BB:CC:DD:EE:FF"))
        assertNull(OuiDatabase.vendorIn(table, null))
        assertNull(OuiDatabase.vendorIn(table, ""))
        assertNull(OuiDatabase.vendorIn(table, "00:11"))
        assertNull(OuiDatabase.vendorIn(emptyMap(), "00:03:93:AA:BB:CC"))
    }

    @Test
    fun `vendor with no assets degrades to unknown instead of crashing`() {
        val context = FakeContext()
        assertEquals(0, OuiDatabase.size(context))
        assertNull(OuiDatabase.vendor(context, "00:03:93:AA:BB:CC"))
        assertFalse(OuiDatabase.isKnown(context, "00:03:93:AA:BB:CC"))
    }
}
