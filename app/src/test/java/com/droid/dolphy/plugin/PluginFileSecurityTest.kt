package com.droid.dolphy.plugin

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests for [PluginFileSecurity], the pure logic behind the plugin manager
 * overhaul: SHA-256 fingerprints, capability review (declared vs detected)
 * and the per-plugin file list that uninstall must remove completely.
 * Pure JVM — no Context, no Robolectric.
 */
class PluginFileSecurityTest {

    // ------------------------------------------------------------------
    // SHA-256
    // ------------------------------------------------------------------

    @Test
    fun sha256Hex_matchesKnownVector() {
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            PluginFileSecurity.sha256Hex("abc"),
        )
        assertEquals(
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            PluginFileSecurity.sha256Hex(""),
        )
    }

    @Test
    fun sha256Hex_byteArrayAndTextAgree() {
        val source = "__id__ = \"wifi_scanner\"\nhttpRequest(\"https://example.test\")\n"
        assertEquals(
            PluginFileSecurity.sha256Hex(source.toByteArray(Charsets.UTF_8)),
            PluginFileSecurity.sha256Hex(source),
        )
    }

    @Test
    fun shortHash_keepsHeadAndTail() {
        val full = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
        assertEquals("ba7816bf…15ad", PluginFileSecurity.shortHash(full))
        assertEquals("", PluginFileSecurity.shortHash(""))
        assertEquals("abc", PluginFileSecurity.shortHash("abc"))
    }

    // ------------------------------------------------------------------
    // Capability review
    // ------------------------------------------------------------------

    @Test
    fun declaredCapabilities_parsesPermissionsList() {
        val source = """
            __id__ = "demo"
            __permissions__ = ["network", "files", "not_a_real_capability"]
        """.trimIndent()
        assertEquals(listOf("network", "files"), PluginFileSecurity.declaredCapabilities(source))
    }

    @Test
    fun declaredCapabilities_emptyWithoutDeclaration() {
        assertEquals(
            emptyList<String>(),
            PluginFileSecurity.declaredCapabilities("__id__ = \"demo\"\nhttpRequest(\"https://x\")\n"),
        )
    }

    @Test
    fun detectedCapabilities_findsUsedApis() {
        val source = """
            __id__ = "demo"
            def run():
                httpRequest("https://example.test")
                rootExec("id")
        """.trimIndent()
        assertEquals(listOf("network", "root"), PluginFileSecurity.detectedCapabilities(source))
    }

    @Test
    fun inferCapabilities_declaredFirstThenDetected() {
        val source = """
            __id__ = "demo"
            __permissions__ = ["wifi"]
            def run():
                httpRequest("https://example.test")
        """.trimIndent()
        assertEquals(listOf("wifi", "network"), PluginFileSecurity.inferCapabilities(source))
        // Declared and detected overlap: each capability appears once.
        val overlap = "__permissions__ = [\"network\"]\nhttpRequest(\"https://x\")\n"
        assertEquals(listOf("network"), PluginFileSecurity.inferCapabilities(overlap))
    }

    @Test
    fun riskyCapabilities_coverPowerfulAccess() {
        assertTrue(PluginFileSecurity.riskyCapabilities.containsAll(listOf("root", "shizuku", "shell", "dex", "ble_spam")))
        assertFalse(PluginFileSecurity.riskyCapabilities.contains("network"))
    }

    // ------------------------------------------------------------------
    // Uninstall file list
    // ------------------------------------------------------------------

    @Test
    fun locationsFor_coversEveryPerPluginLocation() {
        val root = File(System.getProperty("java.io.tmpdir"), "dolphy-plugin-test-${System.nanoTime()}")
        val pluginsDir = File(root, "dolphy_plugins")
        val filesDir = File(root, "files")
        val cacheDir = File(root, "cache")
        val codeCacheDir = File(root, "code_cache")
        val locations = PluginFileSecurity.locationsFor("wifi_scanner", pluginsDir, filesDir, cacheDir, codeCacheDir)
            .map { it.path }
        assertTrue(locations.contains(File(pluginsDir, "sources/wifi_scanner.dolphyplugin").path))
        assertTrue(locations.contains(File(pluginsDir, "meta/wifi_scanner.json").path))
        assertTrue(locations.contains(File(filesDir, "dolphy_plugins_data/wifi_scanner").path))
        assertTrue(locations.contains(File(cacheDir, "plugin_camera/wifi_scanner").path))
        assertTrue(locations.contains(File(codeCacheDir, "dolphy_plugin_dex/wifi_scanner").path))
        assertTrue(locations.contains(File(cacheDir, "shared_plugins/wifi_scanner.dolphyplugin").path))
    }

    @Test
    fun deletePluginFiles_removesAllLocationsAndReportsCount() {
        val root = File(System.getProperty("java.io.tmpdir"), "dolphy-plugin-test-${System.nanoTime()}")
        val pluginsDir = File(root, "dolphy_plugins")
        val filesDir = File(root, "files")
        val cacheDir = File(root, "cache")
        val codeCacheDir = File(root, "code_cache")
        // Plant one file in every location, including nested files.
        PluginFileSecurity.locationsFor("demo", pluginsDir, filesDir, cacheDir, codeCacheDir)
            .forEach { location ->
                if (location.name.endsWith(".json") || location.name.endsWith(".dolphyplugin") ||
                    location.name.endsWith(".js") || location.name.endsWith(".plugin")
                ) {
                    location.parentFile?.mkdirs()
                    location.writeText("x")
                } else {
                    File(location, "nested").mkdirs()
                    File(location, "nested/deep.txt").writeText("x")
                    File(location, "top.txt").writeText("x")
                }
            }
        val result = PluginFileSecurity.deletePluginFiles("demo", pluginsDir, filesDir, cacheDir, codeCacheDir)
        assertEquals(emptyList<String>(), result.leftovers)
        assertTrue("expected files removed, got ${result.removedFiles}", result.removedFiles >= 11)
        PluginFileSecurity.locationsFor("demo", pluginsDir, filesDir, cacheDir, codeCacheDir)
            .forEach { assertFalse("leftover: ${it.path}", it.exists()) }
        root.deleteRecursively()
    }

    @Test
    fun deletePluginFiles_missingPluginIsClean() {
        val root = File(System.getProperty("java.io.tmpdir"), "dolphy-plugin-test-${System.nanoTime()}")
        val result = PluginFileSecurity.deletePluginFiles(
            "never_installed",
            File(root, "dolphy_plugins"), File(root, "files"), File(root, "cache"), File(root, "code_cache"),
        )
        assertEquals(0, result.removedFiles)
        assertEquals(emptyList<String>(), result.leftovers)
    }

    @Test
    fun deleteRecursivelyCounted_countsNestedFiles() {
        val dir = File(System.getProperty("java.io.tmpdir"), "dolphy-plugin-test-${System.nanoTime()}")
        File(dir, "a/b").mkdirs()
        File(dir, "a/b/c.txt").writeText("x")
        File(dir, "d.txt").writeText("x")
        assertEquals(2, PluginFileSecurity.deleteRecursivelyCounted(dir))
        assertFalse(dir.exists())
        assertEquals(0, PluginFileSecurity.deleteRecursivelyCounted(dir))
    }
}
