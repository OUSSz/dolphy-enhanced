package com.droid.dolphy

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Theme sections: the user-facing areas of the app that can each carry their
 * own accent colour. This follows the Functions screen grouping
 * ([functionDestinationSections]) with NFC and Network split out of "Other",
 * because they are big enough areas to deserve their own accent.
 */
enum class ThemeSection(val key: String) {
    BLUETOOTH("bluetooth"),
    INFRARED("infrared"),
    NFC("nfc"),
    NETWORK("network"),
    OTHER("other"),
    PLUGINS("plugins");

    companion object {
        fun fromKey(key: String?): ThemeSection? =
            values().firstOrNull { it.key == key?.trim()?.lowercase() }
    }
}

/**
 * Maps a navigation route (as in the inner NavHost of [MainScaffold]) to the
 * theme section it belongs to. Unknown routes fall back to [ThemeSection.OTHER]
 * so they keep the global accent.
 */
fun themeSectionForRoute(route: String?): ThemeSection {
    val r = route?.trim()?.lowercase().orEmpty()
    if (r.isEmpty()) return ThemeSection.OTHER
    return when {
        r.startsWith("ble_section/") -> ThemeSection.BLUETOOTH
        "nfc" in r || "card_database" in r -> ThemeSection.NFC
        r.startsWith("plugin") || r.contains("/plugin") -> ThemeSection.PLUGINS
        r.startsWith("ir_") || r.contains("/ir_") ||
            "universal_remotes" in r || "user_ir_remote" in r -> ThemeSection.INFRARED
        r.startsWith("ble_") || r.startsWith("bluetooth") || r.contains("/bluetooth") ||
            "bond_spam" in r || "audio_scanner" in r || "scooter_hack" in r ||
            "nrf_scanner" in r || "dolphy_chat" in r || r == "hid" -> ThemeSection.BLUETOOTH
        "network" in r || r.startsWith("lan_") || r.contains("/lan_") ||
            "my_cam" in r || "wifi_print" in r || "smarttv_cast" in r -> ThemeSection.NETWORK
        else -> ThemeSection.OTHER
    }
}

/**
 * A saved theme: one global accent plus an optional accent per section.
 * Stored as JSON in SharedPreferences and shared verbatim by export/import,
 * so the same shape is used for persistence and for files.
 *
 * [globalAccentArgb] is the seed colour for the Material tonal scheme; it is
 * only used when [adaptive] is false. When [adaptive] is true the system
 * wallpaper colours win and the stored accents are kept for later.
 */
@Serializable
data class ThemePreset(
    val id: String,
    val name: String,
    val builtIn: Boolean = false,
    val adaptive: Boolean = false,
    val globalAccentArgb: Int,
    val sectionAccents: Map<String, Int> = emptyMap(),
)

/**
 * Pure logic for theme presets: built-ins, JSON (de)serialisation with
 * validation, and per-section accent resolution. Persistence
 * (SharedPreferences read/write in [SpamViewModel]) is not covered here —
 * only the transformations the ViewModel delegates to.
 */
object ThemePresets {

    const val MAX_NAME_LENGTH = 40

    /** Matches [OrangeAccent], the default global accent. */
    const val DEFAULT_GLOBAL_ACCENT_ARGB: Int = 0xFFFF6600.toInt()

    private val json = Json { ignoreUnknownKeys = true }

    val BUILT_IN: List<ThemePreset> = listOf(
        ThemePreset(
            id = "builtin-dolphy",
            name = "Dolphy",
            builtIn = true,
            globalAccentArgb = 0xFFFF6600.toInt(),
            sectionAccents = mapOf(
                "bluetooth" to 0xFFF98022.toInt(),
                "infrared" to 0xFFFF5252.toInt(),
                "nfc" to 0xFF18FFFF.toInt(),
                "network" to 0xFF69F0AE.toInt(),
                "other" to 0xFFE040FB.toInt(),
                "plugins" to 0xFFFF6600.toInt(),
            ),
        ),
        ThemePreset(
            id = "builtin-ember",
            name = "Ember",
            builtIn = true,
            globalAccentArgb = 0xFFFF5252.toInt(),
            sectionAccents = mapOf(
                "bluetooth" to 0xFFFF7043.toInt(),
                "infrared" to 0xFFFF1744.toInt(),
                "nfc" to 0xFFFFB300.toInt(),
                "network" to 0xFFFF8A65.toInt(),
                "other" to 0xFFEC407A.toInt(),
                "plugins" to 0xFFFF5252.toInt(),
            ),
        ),
        ThemePreset(
            id = "builtin-ocean",
            name = "Ocean",
            builtIn = true,
            globalAccentArgb = 0xFF00B0FF.toInt(),
            sectionAccents = mapOf(
                "bluetooth" to 0xFF40C4FF.toInt(),
                "infrared" to 0xFF448AFF.toInt(),
                "nfc" to 0xFF18FFFF.toInt(),
                "network" to 0xFF00E5FF.toInt(),
                "other" to 0xFF7C4DFF.toInt(),
                "plugins" to 0xFF00B0FF.toInt(),
            ),
        ),
        ThemePreset(
            id = "builtin-forest",
            name = "Forest",
            builtIn = true,
            globalAccentArgb = 0xFF00C853.toInt(),
            sectionAccents = mapOf(
                "bluetooth" to 0xFF00E676.toInt(),
                "infrared" to 0xFF64DD17.toInt(),
                "nfc" to 0xFF00BFA5.toInt(),
                "network" to 0xFF76FF03.toInt(),
                "other" to 0xFF00C853.toInt(),
                "plugins" to 0xFF69F0AE.toInt(),
            ),
        ),
    )

    fun isOpaque(argb: Int): Boolean = (argb ushr 24) == 0xFF

    /** Null when the preset is not usable: blank/overlong name, bad colours, unknown section keys. */
    fun validate(preset: ThemePreset): Boolean {
        if (preset.id.isBlank()) return false
        if (preset.name.isBlank() || preset.name.length > MAX_NAME_LENGTH) return false
        if (!isOpaque(preset.globalAccentArgb)) return false
        if (preset.sectionAccents.size > ThemeSection.values().size) return false
        for ((key, argb) in preset.sectionAccents) {
            if (ThemeSection.fromKey(key) == null) return false
            if (!isOpaque(argb)) return false
        }
        return true
    }

    fun encode(preset: ThemePreset): String = json.encodeToString(preset)

    /** Returns null for malformed JSON or for a preset that fails [validate]. */
    fun decode(raw: String?): ThemePreset? {
        if (raw.isNullOrBlank()) return null
        return runCatching { json.decodeFromString<ThemePreset>(raw) }
            .getOrNull()
            ?.takeIf(::validate)
    }

    fun encodeList(presets: List<ThemePreset>): String = json.encodeToString(presets)

    /** Decodes stored custom presets, silently dropping invalid entries. */
    fun decodeList(raw: String?): List<ThemePreset> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<ThemePreset>>(raw) }
            .getOrDefault(emptyList())
            .filter(::validate)
            .filter { !it.builtIn }
    }

    fun encodeSectionAccents(accents: Map<String, Int>): String = json.encodeToString(accents)

    /** Decodes stored per-section accents, dropping unknown sections and non-opaque colours. */
    fun decodeSectionAccents(raw: String?): Map<String, Int> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching { json.decodeFromString<Map<String, Int>>(raw) }
            .getOrDefault(emptyMap())
            .filterKeys { ThemeSection.fromKey(it) != null }
            .filterValues(::isOpaque)
    }

    /** A section accent wins over the global accent; a missing or bad override falls back to global. */
    fun resolveSectionAccent(
        section: ThemeSection,
        overrides: Map<String, Int>,
        globalAccentArgb: Int,
    ): Int {
        val override = overrides[section.key]
        return if (override != null && isOpaque(override)) override else globalAccentArgb
    }

    /** Returns [base] unless a preset with that name exists, then "base (2)", "base (3)", ... */
    fun uniqueName(base: String, existingNames: Collection<String>): String {
        if (base !in existingNames) return base
        var n = 2
        while ("$base ($n)" in existingNames) n++
        return "$base ($n)"
    }

    fun newId(): String = java.util.UUID.randomUUID().toString()
}
