package com.droid.dolphy.plugin.ai

import com.droid.dolphy.FakeContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests for [AiModuleProvider]'s pure logic: [AiModuleProvider.sanitize] and
 * the config round-trip through [AiKeyStore]. The network call itself is not
 * unit-tested — it needs a live provider endpoint and a key.
 */
class AiModuleProviderTest {

    @Test
    fun `sanitize strips markdown fences`() {
        val raw = "```python\n__id__ = \"x\"\n__name__ = \"X\"\n```"
        assertEquals("__id__ = \"x\"\n__name__ = \"X\"\n", AiModuleProvider.sanitize(raw))
    }

    @Test
    fun `sanitize drops prose before the plugin header`() {
        val raw = "Here is your plugin:\n\n__id__ = \"x\"\n__name__ = \"X\"\n"
        assertEquals("__id__ = \"x\"\n__name__ = \"X\"\n", AiModuleProvider.sanitize(raw))
    }

    @Test
    fun `sanitize leaves plain plugin code alone apart from a trailing newline`() {
        val raw = "__id__ = \"x\"\n__name__ = \"X\""
        assertEquals("__id__ = \"x\"\n__name__ = \"X\"\n", AiModuleProvider.sanitize(raw))
    }

    @Test
    fun `config round-trips base url model and key`() {
        val context = FakeContext()
        val provider = AiModuleProvider(
            context,
            AiKeyStore(context) { throw IllegalStateException("no keystore") },
        )
        provider.save(
            AiModuleProvider.Config(
                baseUrl = "https://example.test/v1/",
                apiKey = "sk-round-trip",
                model = "test-model",
            ),
        )

        val loaded = provider.load()
        assertEquals("https://example.test/v1", loaded.baseUrl)
        assertEquals("sk-round-trip", loaded.apiKey)
        assertEquals("test-model", loaded.model)
        assertTrue(loaded.isConfigured)
    }

    @Test
    fun `unconfigured provider reports not configured`() {
        val provider = AiModuleProvider(
            FakeContext(),
            AiKeyStore(FakeContext()) { throw IllegalStateException("no keystore") },
        )
        assertEquals("", provider.load().apiKey)
        assertEquals(AiModuleProvider.DEFAULT_BASE_URL, provider.load().baseUrl)
        assertEquals(AiModuleProvider.DEFAULT_MODEL, provider.load().model)
    }
}
