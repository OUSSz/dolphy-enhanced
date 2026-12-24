package com.droid.dolphy.plugin.ai

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * Stores the AI provider API key.
 *
 * The key lives in [EncryptedSharedPreferences] when the device can provide
 * one — the key is the only real secret the AI generator holds, and the plain
 * `DolphyPrefs` file it used to live in is readable by anything with the
 * app's data. Two safety nets keep this from ever breaking the screen:
 *
 * 1. If the Android Keystore is unavailable (broken keystore, some custom
 *    ROMs, unit tests) creation throws and we fall back to plain
 *    `SharedPreferences` instead of crashing.
 * 2. A key saved by an older version in plain `DolphyPrefs` is migrated on
 *    first read: copied into the secure store, then deleted from the old
 *    file so there is only ever one copy.
 *
 * Base URL and model are not secrets and stay in plain preferences, managed
 * by [AiModuleProvider].
 *
 * The [securePrefsFactory] parameter is a seam for unit tests: the real
 * factory needs a working Android Keystore, which plain JVM tests do not
 * have, so tests inject a factory that throws (fallback path) or returns an
 * in-memory store.
 */
class AiKeyStore(
    context: Context,
    private val securePrefsFactory: () -> SharedPreferences? = {
        createEncryptedPrefs(context.applicationContext)
    },
) {

    private val appContext = context.applicationContext

    private val plainPrefs: SharedPreferences by lazy {
        appContext.getSharedPreferences(PLAIN_PREFS_NAME, Context.MODE_PRIVATE)
    }

    private val legacyPrefs: SharedPreferences by lazy {
        appContext.getSharedPreferences(LEGACY_PREFS_NAME, Context.MODE_PRIVATE)
    }

    /** The encrypted store, or null when the device cannot provide one. Resolved once. */
    private val securePrefs: SharedPreferences? by lazy {
        runCatching { securePrefsFactory() }.getOrNull()
    }

    /** The store actually in use: encrypted when possible, plain otherwise. */
    private val activePrefs: SharedPreferences by lazy {
        securePrefs ?: run {
            Log.w(TAG, "EncryptedSharedPreferences unavailable, using plain prefs for the AI key")
            plainPrefs
        }
    }

    /** True when the key is actually encrypted at rest on this device. */
    val isEncrypted: Boolean
        get() = securePrefs != null

    fun loadKey(): String {
        val stored = activePrefs.getString(KEY_API_KEY, "").orEmpty()
        if (stored.isNotBlank()) return stored
        // One-time migration from the pre-encryption location.
        val legacy = legacyPrefs.getString(KEY_API_KEY, "").orEmpty()
        if (legacy.isBlank()) return ""
        activePrefs.edit().putString(KEY_API_KEY, legacy).apply()
        legacyPrefs.edit().remove(KEY_API_KEY).apply()
        Log.i(TAG, "Migrated AI API key from plain prefs to ${if (isEncrypted) "encrypted" else "plain"} store")
        return legacy
    }

    fun saveKey(key: String) {
        val trimmed = key.trim()
        activePrefs.edit().putString(KEY_API_KEY, trimmed).apply()
        // Never leave a second copy behind in the old location.
        if (legacyPrefs.contains(KEY_API_KEY)) {
            legacyPrefs.edit().remove(KEY_API_KEY).apply()
        }
    }

    fun clearKey() {
        activePrefs.edit().remove(KEY_API_KEY).apply()
        legacyPrefs.edit().remove(KEY_API_KEY).apply()
    }

    companion object {
        private const val TAG = "AiKeyStore"
        private const val SECURE_PREFS_NAME = "dolphy_ai_secure"
        private const val PLAIN_PREFS_NAME = "dolphy_ai_key"
        private const val LEGACY_PREFS_NAME = "DolphyPrefs"
        internal const val KEY_API_KEY = "ai_api_key"

        private fun createEncryptedPrefs(context: Context): SharedPreferences {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            return EncryptedSharedPreferences.create(
                context,
                SECURE_PREFS_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
            )
        }
    }
}
