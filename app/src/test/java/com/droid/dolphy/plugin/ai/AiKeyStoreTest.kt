package com.droid.dolphy.plugin.ai

import android.content.Context
import com.droid.dolphy.FakeContext
import com.droid.dolphy.InMemorySharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests for [AiKeyStore].
 *
 * The real encrypted store needs an Android Keystore, which plain JVM tests
 * do not have, so the factory is injected: one store throws (the fallback
 * path every CI run exercises) and one returns an in-memory store (the
 * encrypted path's read/write/migration logic). What is *not* tested here is
 * the actual AES encryption — that is the library's job, and CI's
 * assembleDebug proves the dependency resolves.
 */
class AiKeyStoreTest {

    private fun throwingFactory(): () -> android.content.SharedPreferences? = {
        throw IllegalStateException("no Android Keystore on the JVM")
    }

    private fun memoryFactory(): () -> android.content.SharedPreferences? =
        { InMemorySharedPreferences() }

    @Test
    fun `fallback store round-trips the key when encryption is unavailable`() {
        val store = AiKeyStore(FakeContext(), throwingFactory())

        assertFalse(store.isEncrypted)
        assertEquals("", store.loadKey())

        store.saveKey("  sk-test-123  ")
        assertEquals("sk-test-123", store.loadKey())
    }

    @Test
    fun `secure store round-trips the key and keeps it out of plain prefs`() {
        val context = FakeContext()
        val store = AiKeyStore(context, memoryFactory())

        assertTrue(store.isEncrypted)
        store.saveKey("sk-secure-1")

        assertEquals("sk-secure-1", store.loadKey())
        assertEquals(
            "",
            context.getSharedPreferences("dolphy_ai_key", Context.MODE_PRIVATE)
                .getString("ai_api_key", ""),
        )
    }

    @Test
    fun `legacy plain-prefs key migrates on first read and is deleted there`() {
        val context = FakeContext()
        val legacy = context.getSharedPreferences("DolphyPrefs", Context.MODE_PRIVATE)
        legacy.edit().putString("ai_api_key", "sk-legacy-9").apply()

        val store = AiKeyStore(context, throwingFactory())
        assertEquals("sk-legacy-9", store.loadKey())

        assertFalse(legacy.contains("ai_api_key"))
        assertEquals("sk-legacy-9", store.loadKey())
    }

    @Test
    fun `saving a key removes any legacy copy`() {
        val context = FakeContext()
        val legacy = context.getSharedPreferences("DolphyPrefs", Context.MODE_PRIVATE)
        legacy.edit().putString("ai_api_key", "sk-old").apply()

        AiKeyStore(context, throwingFactory()).saveKey("sk-new")

        assertFalse(legacy.contains("ai_api_key"))
    }

    @Test
    fun `clear removes the key from both stores`() {
        val context = FakeContext()
        val store = AiKeyStore(context, throwingFactory())
        store.saveKey("sk-to-clear")
        context.getSharedPreferences("DolphyPrefs", Context.MODE_PRIVATE)
            .edit().putString("ai_api_key", "sk-stale").apply()

        store.clearKey()

        assertEquals("", store.loadKey())
        assertFalse(
            context.getSharedPreferences("DolphyPrefs", Context.MODE_PRIVATE)
                .contains("ai_api_key"),
        )
    }
}
