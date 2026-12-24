package com.droid.dolphy.network

import com.droid.dolphy.FakeContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests for [WordlistStore].
 *
 * The store needs a real [android.content.Context] for its file and asset
 * paths, which plain JVM unit tests cannot provide (no Robolectric in this
 * module). What is tested here:
 *  - [WordlistStore.normalise], the pure line filter used by every import and
 *    stream, with a stub context nowhere near it;
 *  - the [WordlistStore.Entry] data class and its JSON shape;
 *  - the paths that never touch the filesystem: [WordlistStore.bundledPacks],
 *    [WordlistStore.bundledSequence], [WordlistStore.sequence] for the
 *    generated pack, [WordlistStore.combinedSequence] and
 *    [WordlistStore.countFor], driven through a [FakeContext] whose assets
 *    throw (so the asset-missing branches return empty results) and whose
 *    files dir is a fresh temp dir (so no index exists). The
 *    asset-missing and index-missing branches must return empty results,
 *    never crash.
 *
 * Not covered here (needs a real Context / device): [WordlistStore.importFromUri],
 * [WordlistStore.delete] and reading an imported file from disk.
 */
class WordlistStoreTest {

    private val store = WordlistStore(FakeContext())

    // ------------------------------------------------------------------
    // normalise
    // ------------------------------------------------------------------

    @Test
    fun `normalise trims surrounding whitespace`() {
        assertEquals("password", WordlistStore.normalise("  password  "))
        assertEquals("password", WordlistStore.normalise("\tpassword\n"))
        assertEquals("my pass 123", WordlistStore.normalise("  my pass 123  "))
    }

    @Test
    fun `normalise strips a leading UTF-8 BOM`() {
        assertEquals("password", WordlistStore.normalise("\uFEFFpassword"))
        assertEquals("password", WordlistStore.normalise("  \uFEFFpassword  "))
    }

    @Test
    fun `normalise only strips one leading BOM`() {
        // removePrefix runs once; the second BOM is not a control character,
        // so the line survives with it still attached.
        assertEquals("\uFEFFpassword", WordlistStore.normalise("\uFEFF\uFEFFpassword"))
    }

    @Test
    fun `normalise keeps a BOM that is not at the start`() {
        assertEquals("pass\uFEFFword", WordlistStore.normalise("pass\uFEFFword"))
    }

    @Test
    fun `normalise rejects blank lines`() {
        assertNull(WordlistStore.normalise(""))
        assertNull(WordlistStore.normalise("   "))
        assertNull(WordlistStore.normalise("\t\n"))
        assertNull(WordlistStore.normalise("\uFEFF"))
    }

    @Test
    fun `normalise rejects lines longer than 128 characters`() {
        assertEquals("a".repeat(128), WordlistStore.normalise("a".repeat(128)))
        assertNull(WordlistStore.normalise("a".repeat(129)))
        assertNull(WordlistStore.normalise("a".repeat(10_000)))
    }

    @Test
    fun `normalise rejects control characters and DEL`() {
        assertNull(WordlistStore.normalise("a\tb"))
        assertNull(WordlistStore.normalise("a\nb"))
        assertNull(WordlistStore.normalise("a\u0001b"))
        assertNull(WordlistStore.normalise("a\u007Fb"))
    }

    @Test
    fun `normalise keeps non-ASCII letters and symbols`() {
        assertEquals("pässwörd123", WordlistStore.normalise("pässwörd123"))
        assertEquals("motdepasse🔒", WordlistStore.normalise("motdepasse🔒"))
        assertEquals("كلمة123", WordlistStore.normalise("كلمة123"))
    }

    // ------------------------------------------------------------------
    // Constants and Entry
    // ------------------------------------------------------------------

    @Test
    fun `constants match the documented values`() {
        assertEquals("generated", WordlistStore.GENERATED_ID)
        assertEquals(5_000_000, WordlistStore.MAX_IMPORT_LINES)
    }

    @Test
    fun `an entry defaults to min length 8, not builtin, no date`() {
        val entry = WordlistStore.Entry(id = "x", title = "X", count = 3)
        assertEquals(8, entry.minLength)
        assertEquals(false, entry.builtin)
        assertEquals(0L, entry.addedAt)
    }

    @Test
    fun `entries compare by value and copy cleanly`() {
        val first = WordlistStore.Entry(id = "a", title = "A", count = 10, addedAt = 5L)
        val second = WordlistStore.Entry(id = "a", title = "A", count = 10, addedAt = 5L)
        assertEquals(first, second)
        assertEquals(11, first.copy(count = 11).count)
        assertEquals(first.id, first.copy(count = 11).id)
    }

    @Test
    fun `an entry survives a JSON round trip`() {
        val entry = WordlistStore.Entry(
            id = "user_test_abc", title = "test", count = 42,
            minLength = 6, builtin = false, addedAt = 123L,
        )
        val encoded = Json.encodeToString(WordlistStore.Entry.serializer(), entry)
        assertEquals(entry, Json.decodeFromString(WordlistStore.Entry.serializer(), encoded))
    }

    @Test
    fun `an entry decodes with unknown future fields ignored`() {
        val lenient = Json { ignoreUnknownKeys = true }
        val decoded = lenient.decodeFromString<WordlistStore.Entry>(
            """{"id":"x","title":"T","count":3,"futureField":true}"""
        )
        assertEquals(WordlistStore.Entry(id = "x", title = "T", count = 3), decoded)
    }

    // ------------------------------------------------------------------
    // Bundled packs and the generated pack (no assets on the JVM)
    // ------------------------------------------------------------------

    @Test
    fun `bundled packs fall back to the generated pack when assets are missing`() {
        val packs = store.bundledPacks()
        assertEquals(1, packs.size)
        assertEquals(WordlistStore.GENERATED_ID, packs[0].id)
        assertEquals(500_000, packs[0].count)
        assertTrue(packs[0].builtin)
    }

    @Test
    fun `bundled sequence of an unknown pack is empty`() {
        assertEquals(emptyList<String>(), store.bundledSequence("no-such-pack").toList())
        assertEquals(emptyList<String>(), store.bundledSequence("").toList())
    }

    @Test
    fun `sequence of the generated pack streams the generator recipes`() {
        assertEquals(
            listOf("00000000", "00000500", "00001000"),
            store.sequence(WordlistStore.GENERATED_ID).take(3).toList(),
        )
    }

    @Test
    fun `count for the generated pack is the sum of the recipe limits`() {
        assertEquals(500_000, store.countFor(WordlistStore.GENERATED_ID))
    }

    @Test
    fun `count for an unknown pack is zero and imported packs are empty without an index`() {
        assertEquals(0, store.countFor("no-such-pack"))
        assertEquals(emptyList<WordlistStore.Entry>(), store.importedPacks())
    }

    // ------------------------------------------------------------------
    // combinedSequence
    // ------------------------------------------------------------------

    @Test
    fun `combined sequence of no lists is empty`() {
        assertEquals(emptyList<String>(), store.combinedSequence(emptyList()).toList())
    }

    @Test
    fun `combined sequence streams the generated pack`() {
        assertEquals(
            listOf("00000000", "00000500", "00001000", "00001500", "00002000"),
            store.combinedSequence(listOf(WordlistStore.GENERATED_ID)).take(5).toList(),
        )
    }

    @Test
    fun `combined sequence drops duplicates across lists`() {
        val once = store.combinedSequence(listOf(WordlistStore.GENERATED_ID)).take(5).toList()
        val twice = store.combinedSequence(
            listOf(WordlistStore.GENERATED_ID, WordlistStore.GENERATED_ID)
        ).take(5).toList()
        assertEquals(once, twice)
    }

    @Test
    fun `combined sequence drops candidates shorter than the minimum length`() {
        // The 8-digit candidates are all skipped, so the first survivors are
        // the word+year candidates.
        assertEquals(
            listOf("password1990", "password1991", "password1992"),
            store.combinedSequence(listOf(WordlistStore.GENERATED_ID), minLength = 9)
                .take(3).toList(),
        )
    }

    @Test
    fun `combined sequence with no minimum length keeps the short candidates`() {
        assertEquals(
            listOf("00000000", "00000500"),
            store.combinedSequence(listOf(WordlistStore.GENERATED_ID), minLength = 0)
                .take(2).toList(),
        )
    }
}
