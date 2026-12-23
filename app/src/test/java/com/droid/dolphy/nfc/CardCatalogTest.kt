package com.droid.dolphy.nfc

import android.test.mock.MockContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests for [CardCatalog] and [NfcCard].
 *
 * Loading the real catalogue needs a [android.content.Context] whose assets
 * hold `nfc/cards.json`, which plain JVM unit tests cannot provide (no
 * Robolectric in this module). The search and category logic is therefore
 * tested against a hand-seeded catalogue injected into [CardCatalog]'s
 * private cache via reflection, and reset after every test. The [NfcCard]
 * data class, its [NfcCard.technical] view and its JSON shape need no
 * Context at all. The asset-missing branch — no catalogue on disk — must
 * return an empty list, never crash.
 */
class CardCatalogTest {

    private val context = MockContext()

    private val classic = NfcCard(
        id = "mifare-classic-1k",
        name = "MIFARE Classic 1K",
        category = "Access",
        standard = "ISO 14443-A",
        freq = "13.56 MHz",
        memory = "1 KB",
        security = "Weak: keys recoverable",
        atqa = "0x0004",
        sak = "0x08",
        notes = "Common access card",
    )
    private val ntag = NfcCard(
        id = "ntag213",
        name = "NTAG213",
        category = "NFC Forum",
        standard = "ISO 14443-A",
        freq = "13.56 MHz",
        memory = "144 bytes",
        security = "No crypto",
        atqa = "0x0044",
        sak = "0x00",
        notes = "Blank tag",
    )
    private val visa = NfcCard(
        id = "emv-visa",
        name = "Visa payWave",
        category = "Payment",
        standard = "EMV",
        freq = "13.56 MHz",
        security = "EMV cryptogram",
        aid = "A0000000031010",
        notes = "Contactless payment",
    )
    private val seeded = listOf(classic, ntag, visa)

    private val cacheField = CardCatalog::class.java.getDeclaredField("cache").apply {
        isAccessible = true
    }

    private fun seedCache(cards: List<NfcCard> = seeded) {
        cacheField.set(CardCatalog, cards)
    }

    @After
    fun resetCache() {
        cacheField.set(CardCatalog, null)
    }

    // ------------------------------------------------------------------
    // NfcCard data class
    // ------------------------------------------------------------------

    @Test
    fun `a card defaults every optional field to blank`() {
        val card = NfcCard(id = "x", name = "X", category = "Y")
        assertEquals("", card.standard)
        assertEquals("", card.freq)
        assertEquals("", card.memory)
        assertEquals("", card.security)
        assertEquals("", card.atqa)
        assertEquals("", card.sak)
        assertEquals("", card.aid)
        assertEquals("", card.notes)
    }

    @Test
    fun `cards compare by value`() {
        assertEquals(classic, classic.copy())
        assertEquals(classic, NfcCard(
            id = "mifare-classic-1k", name = "MIFARE Classic 1K", category = "Access",
            standard = "ISO 14443-A", freq = "13.56 MHz", memory = "1 KB",
            security = "Weak: keys recoverable", atqa = "0x0004", sak = "0x08",
            notes = "Common access card",
        ))
    }

    @Test
    fun `a card survives a JSON round trip`() {
        val encoded = Json.encodeToString(NfcCard.serializer(), classic)
        assertEquals(classic, Json.decodeFromString(NfcCard.serializer(), encoded))
    }

    @Test
    fun `a card decodes with missing optional fields and unknown keys ignored`() {
        val lenient = Json { ignoreUnknownKeys = true }
        val decoded = lenient.decodeFromString<NfcCard>(
            """{"id":"x","name":"X","category":"Y","futureField":1}"""
        )
        assertEquals(NfcCard(id = "x", name = "X", category = "Y"), decoded)
    }

    // ------------------------------------------------------------------
    // NfcCard.technical
    // ------------------------------------------------------------------

    @Test
    fun `technical lists the filled fields in fixed order`() {
        assertEquals(
            listOf(
                "Standard" to "ISO 14443-A",
                "Frequency" to "13.56 MHz",
                "Memory" to "1 KB",
                "Security" to "Weak: keys recoverable",
                "ATQA" to "0x0004",
                "SAK" to "0x08",
            ),
            classic.technical,
        )
    }

    @Test
    fun `technical includes the AID and drops blank or whitespace-only fields`() {
        assertEquals(
            listOf(
                "Standard" to "EMV",
                "Frequency" to "13.56 MHz",
                "Security" to "EMV cryptogram",
                "AID" to "A0000000031010",
            ),
            visa.technical,
        )
        val sparse = NfcCard(id = "x", name = "X", category = "Y", standard = " ", sak = "0x08")
        assertEquals(listOf("SAK" to "0x08"), sparse.technical)
    }

    @Test
    fun `technical of a bare card is empty`() {
        assertEquals(emptyList<Pair<String, String>>(), NfcCard(id = "x", name = "X", category = "Y").technical)
    }

    // ------------------------------------------------------------------
    // all / categories / search over the seeded cache
    // ------------------------------------------------------------------

    @Test
    fun `all returns the cached catalogue without touching assets`() {
        seedCache()
        assertEquals(seeded, CardCatalog.all(context))
    }

    @Test
    fun `categories are distinct and sorted`() {
        seedCache()
        assertEquals(listOf("Access", "NFC Forum", "Payment"), CardCatalog.categories(context))
    }

    @Test
    fun `categories of an empty catalogue are empty`() {
        seedCache(emptyList())
        assertEquals(emptyList<String>(), CardCatalog.categories(context))
    }

    @Test
    fun `an empty or blank query returns every card`() {
        seedCache()
        assertEquals(seeded, CardCatalog.search(context, ""))
        assertEquals(seeded, CardCatalog.search(context, "   "))
    }

    @Test
    fun `search matches the name case-insensitively`() {
        seedCache()
        assertEquals(listOf(classic), CardCatalog.search(context, "mifare"))
        assertEquals(listOf(classic), CardCatalog.search(context, "MIFARE"))
        assertEquals(listOf(classic), CardCatalog.search(context, "  classic  "))
    }

    @Test
    fun `search matches standard, security, notes and memory`() {
        seedCache()
        assertEquals(listOf(classic, ntag), CardCatalog.search(context, "iso 14443-a"))
        assertEquals(listOf(classic), CardCatalog.search(context, "weak"))
        assertEquals(listOf(ntag), CardCatalog.search(context, "blank"))
        assertEquals(listOf(ntag), CardCatalog.search(context, "144 bytes"))
        assertEquals(listOf(visa), CardCatalog.search(context, "cryptogram"))
    }

    @Test
    fun `search matches the technical identifiers`() {
        seedCache()
        assertEquals(listOf(classic), CardCatalog.search(context, "0x08"))
        assertEquals(listOf(ntag), CardCatalog.search(context, "0x0044"))
        assertEquals(listOf(visa), CardCatalog.search(context, "a0000000031010"))
    }

    @Test
    fun `search matches the category itself`() {
        seedCache()
        assertEquals(listOf(visa), CardCatalog.search(context, "payment"))
    }

    @Test
    fun `search with a category filter narrows the results`() {
        seedCache()
        assertEquals(listOf(classic), CardCatalog.search(context, "", "Access"))
        assertEquals(listOf(visa), CardCatalog.search(context, "visa", "Payment"))
        assertEquals(emptyList<NfcCard>(), CardCatalog.search(context, "visa", "Access"))
        assertEquals(emptyList<NfcCard>(), CardCatalog.search(context, "iso", "Payment"))
    }

    @Test
    fun `search with no match returns an empty list`() {
        seedCache()
        assertEquals(emptyList<NfcCard>(), CardCatalog.search(context, "zzz-no-such-card"))
        assertEquals(emptyList<NfcCard>(), CardCatalog.search(context, "mifare", "Payment"))
    }

    @Test
    fun `all returns an empty list when the asset is missing instead of crashing`() {
        // Cache is null here (reset after every test); the stub context has
        // no assets, so loading fails and the catalogue is empty.
        assertEquals(emptyList<NfcCard>(), CardCatalog.all(context))
        assertTrue(CardCatalog.search(context, "mifare").isEmpty())
    }
}
