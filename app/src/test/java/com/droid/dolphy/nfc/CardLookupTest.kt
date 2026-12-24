package com.droid.dolphy.nfc

import com.droid.dolphy.nfc.db.NfcScanEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests for [CardLookup]: resolving a scanned tag against the card database.
 *
 * The matcher is pure Kotlin — no Context, no Android types — so the real
 * catalogue shape is reproduced here with a hand-built list. The crowded
 * cases come straight from `assets/nfc/cards.json`: seven cards share
 * ATQA 0x0044 / SAK 0x00 and five share ATQA 0x0344 / SAK 0x20, so those
 * pairs must never produce a confident single answer on their own.
 */
class CardLookupTest {

    private val classic1k = NfcCard(
        id = "mifare_classic_1k", name = "MIFARE Classic 1K", category = "storage",
        standard = "ISO/IEC 14443-A", atqa = "0x0004", sak = "0x08",
    )
    private val classic4k = NfcCard(
        id = "mifare_classic_4k", name = "MIFARE Classic 4K", category = "storage",
        standard = "ISO/IEC 14443-A", atqa = "0x0002", sak = "0x18",
    )
    private val ultralight = NfcCard(
        id = "mifare_ultralight", name = "MIFARE Ultralight", category = "storage",
        standard = "ISO/IEC 14443-A", atqa = "0x0044", sak = "0x00",
    )
    private val ntag213 = NfcCard(
        id = "ntag213", name = "NTAG213", category = "storage",
        standard = "ISO/IEC 14443-A (NFC Forum Type 2)", atqa = "0x0044", sak = "0x00",
    )
    private val ntag215 = NfcCard(
        id = "ntag215", name = "NTAG215", category = "storage",
        standard = "ISO/IEC 14443-A (NFC Forum Type 2)", atqa = "0x0044", sak = "0x00",
    )
    private val desfireEv1 = NfcCard(
        id = "mifare_desfire_ev1", name = "MIFARE DESFire EV1", category = "secure",
        standard = "ISO/IEC 14443-A", atqa = "0x0344", sak = "0x20",
    )
    private val desfireEv2 = NfcCard(
        id = "mifare_desfire_ev2", name = "MIFARE DESFire EV2", category = "secure",
        standard = "ISO/IEC 14443-A", atqa = "0x0344", sak = "0x20",
    )
    private val plus = NfcCard(
        id = "mifare_plus", name = "MIFARE Plus", category = "storage",
        standard = "ISO/IEC 14443-A", sak = "0x08 / 0x18",
    )
    private val plusX = NfcCard(
        id = "mifare_plus_x", name = "MIFARE Plus X", category = "storage",
        standard = "ISO/IEC 14443-A", sak = "0x10",
    )
    private val visa = NfcCard(
        id = "visa_paywave", name = "Visa payWave", category = "payment",
        standard = "EMV", aid = "A0000000031010",
    )
    private val mastercard = NfcCard(
        id = "mastercard_paypass", name = "Mastercard PayPass", category = "payment",
        standard = "EMV", aid = "A0000000041010",
    )

    private val cards = listOf(
        classic1k, classic4k, ultralight, ntag213, ntag215,
        desfireEv1, desfireEv2, plus, plusX, visa, mastercard,
    )

    private fun scan(
        atqa: String? = null,
        sak: String? = null,
        aids: List<String> = emptyList(),
        ntagType: String? = null,
    ) = ScannedCardSignature(atqa = atqa, sak = sak, aids = aids, ntagType = ntagType)

    // ------------------------------------------------------------------
    // Exact: AID
    // ------------------------------------------------------------------

    @Test
    fun `an EMV AID identifies the payment card exactly`() {
        assertEquals(
            CardLookupResult.Exact(visa, CardMatchReason.AID),
            CardLookup.lookup(cards, scan(aids = listOf("A0000000031010"))),
        )
    }

    @Test
    fun `an AID with extra trailing bytes still matches by prefix`() {
        assertEquals(
            CardLookupResult.Exact(mastercard, CardMatchReason.AID),
            CardLookup.lookup(cards, scan(aids = listOf("A0000000041010FF"))),
        )
    }

    @Test
    fun `AID matching is case-insensitive`() {
        assertEquals(
            CardLookupResult.Exact(visa, CardMatchReason.AID),
            CardLookup.lookup(cards, scan(aids = listOf("a0000000031010"))),
        )
    }

    @Test
    fun `AID wins over ATQA and SAK when both are present`() {
        // A payment card also reports ATQA/SAK; the network still wins.
        assertEquals(
            CardLookupResult.Exact(visa, CardMatchReason.AID),
            CardLookup.lookup(cards, scan(atqa = "0x0344", sak = "0x20", aids = listOf("A0000000031010"))),
        )
    }

    // ------------------------------------------------------------------
    // Exact: NTAG disambiguation
    // ------------------------------------------------------------------

    @Test
    fun `the probed NTAG family pins down the card among the 0x0044 0x00 crowd`() {
        assertEquals(
            CardLookupResult.Exact(ntag213, CardMatchReason.NTAG),
            CardLookup.lookup(cards, scan(atqa = "0x0044", sak = "0x00", ntagType = "NTAG213")),
        )
        assertEquals(
            CardLookupResult.Exact(ntag215, CardMatchReason.NTAG),
            CardLookup.lookup(cards, scan(atqa = "0x0044", sak = "0x00", ntagType = "NTAG215")),
        )
    }

    // ------------------------------------------------------------------
    // Exact: ATQA + SAK pair
    // ------------------------------------------------------------------

    @Test
    fun `a unique ATQA plus SAK pair identifies the card`() {
        assertEquals(
            CardLookupResult.Exact(classic1k, CardMatchReason.ATQA_SAK),
            CardLookup.lookup(cards, scan(atqa = "0x0004", sak = "0x08")),
        )
        assertEquals(
            CardLookupResult.Exact(classic4k, CardMatchReason.ATQA_SAK),
            CardLookup.lookup(cards, scan(atqa = "0x0002", sak = "0x18")),
        )
    }

    @Test
    fun `a card listing several SAKs matches any of them`() {
        // SAK 0x18 belongs to Classic 4K and to MIFARE Plus ("0x08 / 0x18"),
        // so both come back as SAK candidates — the multi-value split works.
        val result = CardLookup.lookup(cards, scan(sak = "0x18"))
        assertTrue(result is CardLookupResult.Candidates)
        val candidates = (result as CardLookupResult.Candidates).candidates
        assertEquals(
            listOf(classic4k, plus).map { it.id }.sorted(),
            candidates.map { it.card.id }.sorted(),
        )
        assertTrue(candidates.all { it.reason == CardMatchReason.SAK })
    }

    // ------------------------------------------------------------------
    // Candidates: shared identifiers
    // ------------------------------------------------------------------

    @Test
    fun `a shared ATQA plus SAK pair returns candidates, never a guess`() {
        val result = CardLookup.lookup(cards, scan(atqa = "0x0044", sak = "0x00"))
        assertTrue(result is CardLookupResult.Candidates)
        val candidates = (result as CardLookupResult.Candidates).candidates
        assertEquals(
            listOf(ultralight, ntag213, ntag215).map { it.id }.sorted(),
            candidates.map { it.card.id }.sorted(),
        )
        assertTrue(candidates.all { it.reason == CardMatchReason.ATQA_SAK })
    }

    @Test
    fun `the DESFire family shares one pair and returns every member as a candidate`() {
        val result = CardLookup.lookup(cards, scan(atqa = "0x0344", sak = "0x20"))
        assertTrue(result is CardLookupResult.Candidates)
        val candidates = (result as CardLookupResult.Candidates).candidates
        assertEquals(
            listOf(desfireEv1, desfireEv2).map { it.id }.sorted(),
            candidates.map { it.card.id }.sorted(),
        )
    }

    @Test
    fun `ATQA alone returns every card sharing it`() {
        val result = CardLookup.lookup(cards, scan(atqa = "0x0044"))
        assertTrue(result is CardLookupResult.Candidates)
        val candidates = (result as CardLookupResult.Candidates).candidates
        assertEquals(
            listOf(ultralight, ntag213, ntag215).map { it.id }.sorted(),
            candidates.map { it.card.id }.sorted(),
        )
        assertTrue(candidates.all { it.reason == CardMatchReason.ATQA })
    }

    @Test
    fun `SAK alone returns every card sharing it`() {
        val result = CardLookup.lookup(cards, scan(sak = "0x10"))
        assertEquals(
            CardLookupResult.Candidates(listOf(CardCandidate(plusX, CardMatchReason.SAK))),
            result,
        )
    }

    // ------------------------------------------------------------------
    // Unknown
    // ------------------------------------------------------------------

    @Test
    fun `an empty signature is unknown`() {
        assertEquals(CardLookupResult.Unknown, CardLookup.lookup(cards, scan()))
    }

    @Test
    fun `identifiers no card has are unknown`() {
        assertEquals(CardLookupResult.Unknown, CardLookup.lookup(cards, scan(atqa = "0x9999", sak = "0x99")))
        assertEquals(CardLookupResult.Unknown, CardLookup.lookup(cards, scan(atqa = "0x9999")))
        assertEquals(CardLookupResult.Unknown, CardLookup.lookup(cards, scan(sak = "0x99")))
        assertEquals(CardLookupResult.Unknown, CardLookup.lookup(cards, scan(aids = listOf("A0000000999999"))))
    }

    @Test
    fun `an empty catalogue is unknown for any signature`() {
        assertEquals(
            CardLookupResult.Unknown,
            CardLookup.lookup(emptyList(), scan(atqa = "0x0004", sak = "0x08")),
        )
    }

    @Test
    fun `an unmatched NTAG probe does not force a wrong exact match`() {
        // Unknown NTAG family + the crowded pair: candidates, not a guess.
        val result = CardLookup.lookup(cards, scan(atqa = "0x0044", sak = "0x00", ntagType = "NTAG999"))
        assertTrue(result is CardLookupResult.Candidates)
    }

    // ------------------------------------------------------------------
    // Normalisation
    // ------------------------------------------------------------------

    @Test
    fun `ATQA matches regardless of byte order`() {
        // Android reports ATQA least-significant byte first; the database
        // stores the conventional form. Both orders must resolve.
        assertEquals(
            CardLookupResult.Exact(classic1k, CardMatchReason.ATQA_SAK),
            CardLookup.lookup(cards, scan(atqa = "0x0400", sak = "0x08")),
        )
    }

    @Test
    fun `hex matching ignores 0x prefix, spaces and case`() {
        assertEquals(
            CardLookupResult.Exact(classic1k, CardMatchReason.ATQA_SAK),
            CardLookup.lookup(cards, scan(atqa = "00 04", sak = "08")),
        )
    }

    @Test
    fun `normalizeHex strips prefix and spaces`() {
        assertEquals("0004", CardLookup.normalizeHex("0x0004"))
        assertEquals("0004", CardLookup.normalizeHex("00 04"))
        assertEquals("A0000000031010", CardLookup.normalizeHex("a0000000031010"))
        assertEquals("", CardLookup.normalizeHex(""))
    }

    // ------------------------------------------------------------------
    // NfcScanEntity -> signature
    // ------------------------------------------------------------------

    @Test
    fun `a scan entity converts to its lookup signature`() {
        val entity = NfcScanEntity(
            scannedAtMillis = 0L,
            uidHex = "04 11 22 33",
            type = "NFC Type 2 Tag",
            techListCsv = "NfcA",
            writable = true,
            maxSizeBytes = null,
            ndefRecordType = null,
            ndefContent = null,
            ndefHex = null,
            ntagType = "NTAG213",
            isReadOnly = false,
            passwordProtectionSupported = true,
            passwordProtectionEnabled = false,
            analysisVerdict = "NTAG: NTAG213",
            emvDetected = false,
            emvInfo = null,
            atqaHex = "0x0044",
            sakHex = "0x00",
            aidsCsv = null,
        )
        assertEquals(
            ScannedCardSignature(atqa = "0x0044", sak = "0x00", aids = emptyList(), ntagType = "NTAG213"),
            entity.toCardSignature(),
        )
        assertEquals(
            CardLookupResult.Exact(ntag213, CardMatchReason.NTAG),
            CardLookup.lookup(cards, entity.toCardSignature()),
        )
    }

    @Test
    fun `aidsCsv splits on commas and drops blanks`() {
        val entity = NfcScanEntity(
            scannedAtMillis = 0L,
            uidHex = "—",
            type = "EMV Contactless",
            techListCsv = "IsoDep",
            writable = null,
            maxSizeBytes = null,
            ndefRecordType = null,
            ndefContent = null,
            ndefHex = null,
            ntagType = null,
            isReadOnly = null,
            passwordProtectionSupported = null,
            passwordProtectionEnabled = null,
            analysisVerdict = "EMV",
            emvDetected = true,
            emvInfo = null,
            atqaHex = null,
            sakHex = null,
            aidsCsv = "A0000000031010, A0000000041010 ,",
        )
        assertEquals(
            listOf("A0000000031010", "A0000000041010"),
            entity.toCardSignature().aids,
        )
        assertEquals(
            CardLookupResult.Exact(visa, CardMatchReason.AID),
            CardLookup.lookup(cards, entity.toCardSignature()),
        )
    }
}
