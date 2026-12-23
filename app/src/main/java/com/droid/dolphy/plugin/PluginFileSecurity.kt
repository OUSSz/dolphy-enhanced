package com.droid.dolphy.plugin

import java.io.File
import java.security.MessageDigest

/**
 * Pure, Android-free helpers behind the plugin manager overhaul:
 *
 *  - SHA-256 hashing of plugin source, so an installed plugin can be shown
 *    with a verifiable fingerprint and a later change detected;
 *  - capability review of plugin source, split into what the author declared
 *    (`__permissions__`) and what the code actually uses;
 *  - the complete list of on-disk locations that belong to one plugin, so
 *    uninstall can remove every file instead of only the source copy.
 *
 * Everything here runs on the plain JVM, which is why it has unit tests.
 * [PluginManager] is the only caller that touches Android APIs.
 */
object PluginFileSecurity {

    // ------------------------------------------------------------------
    // SHA-256
    // ------------------------------------------------------------------

    fun sha256Hex(bytes: ByteArray): String {
        return MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }
    }

    fun sha256Hex(text: String): String = sha256Hex(text.toByteArray(Charsets.UTF_8))

    /** Short, human-readable form of a full hex digest: `ab12cd34…9f0e`. */
    fun shortHash(sha256: String): String {
        if (sha256.length < 16) return sha256
        return "${sha256.take(8)}…${sha256.takeLast(4)}"
    }

    // ------------------------------------------------------------------
    // Capability review
    // ------------------------------------------------------------------

    /** Capabilities a plugin may use. Must stay in sync with the labels in strings.xml. */
    val supportedCapabilities: Set<String> = setOf(
        "dex", "download", "network", "files", "ble_spam", "bluetooth", "wifi",
        "infrared", "usb", "root", "shizuku", "shell", "hooks",
    )

    /** Capabilities that give a plugin unusually powerful access and deserve a warning. */
    val riskyCapabilities: Set<String> = setOf("dex", "root", "shizuku", "shell", "ble_spam")

    /**
     * Capabilities the author explicitly declared in a top-level
     * `__permissions__ = ["network", ...]` list. Unknown names are ignored.
     */
    fun declaredCapabilities(source: String): List<String> {
        val declaredBody = Regex("(?ms)^\\s*__permissions__\\s*=\\s*\\[(.*?)]\\s*$")
            .find(source)?.groupValues?.getOrNull(1).orEmpty()
        return Regex("[\"']([^\"']+)[\"']")
            .findAll(declaredBody)
            .map { it.groupValues[1].trim().lowercase().replace('-', '_') }
            .filter { it in supportedCapabilities }
            .distinct()
            .toList()
    }

    /**
     * Capabilities detected from the API calls and identifiers the code
     * actually uses, whether or not the author declared them.
     */
    fun detectedCapabilities(source: String): List<String> {
        val checks = linkedMapOf(
            "dex" to listOf("load_dex_", "loadDex", "export_app_class", "find_java_class"),
            "download" to listOf("download_assets", "httpDownload", "http_download"),
            "network" to listOf("httpRequest", "http_request", "tcpReachable", "portScan", "pingHost"),
            "files" to listOf("filesWrite", "filesRead", "asset_path", "apply_asset"),
            "ble_spam" to listOf("register_ble_mode", "registerBleMode", "bleAdvertise", "advertis"),
            "bluetooth" to listOf("bleStartScan", "bleConnect", "bluetooth", "gatt"),
            "wifi" to listOf("wifi", "WifiManager", "networkSuggest"),
            "infrared" to listOf("infrared", "irTransmit", "ir_remote"),
            "usb" to listOf("UsbManager", "usb", "bad_hid", "bad_usb"),
            "root" to listOf("rootExec", "root_exec"),
            "shizuku" to listOf("shizukuExec", "shizuku_exec"),
            "shell" to listOf("shellExec", "shell_exec", "smartExec"),
            "hooks" to listOf("hook_screen", "hook_action", "hook_surface", "registerScreenHook"),
        )
        return checks.filterValues { tokens -> tokens.any { source.contains(it, ignoreCase = true) } }.keys.toList()
    }

    /** Declared capabilities first, then anything else the code was found to use. */
    fun inferCapabilities(source: String): List<String> {
        return (declaredCapabilities(source) + detectedCapabilities(source)).distinct()
    }

    // ------------------------------------------------------------------
    // Per-plugin files, for a uninstall that leaves nothing behind
    // ------------------------------------------------------------------

    /**
     * Every file or directory that can belong to [pluginId]. Callers pass the
     * app's real roots; the layout mirrors what the plugin runtime writes:
     *
     *  - `dolphy_plugins/sources/<id>.*` — the installed source copy (plus a
     *    `.broken` quarantine copy, if the loader quarantined it);
     *  - `dolphy_plugins/meta/<id>.json` — enabled/pinned/hash metadata;
     *  - `files/dolphy_plugins_data/<id>/` — the plugin's own files, assets
     *    and downloads ([PluginDeviceApis.httpDownload] targets this dir);
     *  - `cache/plugin_camera/<id>/` — photos taken through the plugin API;
     *  - `code_cache/dolphy_plugin_dex/<id>/` — DEX/JAR files loaded by the
     *    plugin ([PluginDexRegistry]);
     *  - `cache/shared_plugins/<id>.dolphyplugin` — the copy staged for Share.
     *
     * SharedPreferences `plugin_prefs_<id>` are storage, not files, and are
     * removed separately by [PluginManager].
     */
    fun locationsFor(
        pluginId: String,
        pluginsDir: File,
        filesDir: File,
        cacheDir: File,
        codeCacheDir: File,
    ): List<File> {
        val safeId = pluginId.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val sourcesDir = File(pluginsDir, "sources")
        val metaDir = File(pluginsDir, "meta")
        return listOf(
            File(sourcesDir, "$safeId.js"),
            File(sourcesDir, "$safeId.dolphyplugin"),
            File(sourcesDir, "$safeId.plugin"),
            File(sourcesDir, "$safeId.js.broken"),
            File(sourcesDir, "$safeId.dolphyplugin.broken"),
            File(sourcesDir, "$safeId.plugin.broken"),
            File(metaDir, "$safeId.json"),
            File(filesDir, "dolphy_plugins_data/$safeId"),
            File(cacheDir, "plugin_camera/$safeId"),
            File(codeCacheDir, "dolphy_plugin_dex/$safeId"),
            File(cacheDir, "shared_plugins/$safeId.dolphyplugin"),
        )
    }

    data class CleanupResult(
        /** Number of files deleted (directories themselves are not counted). */
        val removedFiles: Int,
        /** Locations that still exist after the delete attempt. Empty means clean. */
        val leftovers: List<String>,
    )

    /**
     * Deletes every [locationsFor] entry for [pluginId] (files and directory
     * trees) and reports what could not be removed, so the UI can tell the
     * user whether the uninstall was fully clean.
     */
    fun deletePluginFiles(
        pluginId: String,
        pluginsDir: File,
        filesDir: File,
        cacheDir: File,
        codeCacheDir: File,
    ): CleanupResult {
        val locations = locationsFor(pluginId, pluginsDir, filesDir, cacheDir, codeCacheDir)
        var removed = 0
        val leftovers = mutableListOf<String>()
        for (location in locations) {
            if (!location.exists()) continue
            removed += deleteRecursivelyCounted(location)
            if (location.exists()) {
                leftovers += location.path
            }
        }
        return CleanupResult(removed, leftovers)
    }

    /**
     * Deletes [file] (or a whole directory tree) and returns how many files
     * were removed. Returns 0 when the path does not exist.
     */
    fun deleteRecursivelyCounted(file: File): Int {
        if (!file.exists()) return 0
        if (file.isFile) {
            return if (file.delete()) 1 else 0
        }
        var removed = 0
        file.listFiles()?.forEach { child -> removed += deleteRecursivelyCounted(child) }
        file.delete()
        return removed
    }
}
