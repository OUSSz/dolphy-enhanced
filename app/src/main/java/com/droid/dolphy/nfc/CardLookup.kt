package com.droid.dolphy.nfc

import com.droid.dolphy.nfc.db.NfcScanEntity

/**
 * What a scan actually detected about a tag, reduced to the identifiers the
 * card database knows about: ATQA/SAK (ISO 14443-A anti-collision), the EMV
 * application IDs from the PPSE response, and the NTAG family the analyzer
 * probed for. No Android types here, so the matching is unit-testable on the
 * plain JVM.
 */
data class ScannedCardSignature(
    val atqa: String? = null,
    val sak: String? = null,
    val aids: List<String> = emptyList(),
    val ntagType: String? = null,
)

/** Why a card was suggested for a scan. Shown next to the candidate name. */
enum class CardMatchReason {
    /** An EMV application ID from the tag matched the card's AID. */
    AID,
    /** The probed NTAG family (NTAG213/215/216) named this exact card. */
    NTAG,
    /** ATQA and SAK both matched, and no other card shares the pair. */
    ATQA_SAK,
    /** Only the ATQA matched; several cards can share one ATQA. */
    ATQA,
    /** Only the SAK matched; several cards can share one SAK. */
    SAK,
}

data class CardCandidate(
    val card: NfcCard,
    val reason: CardMatchReason,
)

sealed interface CardLookupResult {
    /** One card identified with confidence. */
    data class Exact(val card: NfcCard, val reason: CardMatchReason) : CardLookupResult
    /** No single card, but these share an identifier with the tag. */
    data class Candidates(val candidates: List<CardCandidate>) : CardLookupResult
    /** Nothing in the database matches what was detected. */
    data object Unknown : CardLookupResult
}

/**
 * Resolves a scanned tag against the card database.
 *
 * Strongest signal wins: a payment AID identifies the payment network, the
 * probed NTAG family pins down NTAG213/215/216 (which all share ATQA 0x0044 /
 * SAK 0x00 with the Ultralight family, so ATQA+SAK alone can never tell them
 * apart), and an ATQA+SAK pair that belongs to exactly one card identifies it.
 * Anything weaker degrades to a candidate list instead of a guess.
 */
object CardLookup {

    fun lookup(cards: List<NfcCard>, signature: ScannedCardSignature): CardLookupResult {
        if (cards.isEmpty()) return CardLookupResult.Unknown

        // 1. EMV application ID — a payment card's AID is unique to its network.
        val aidMatch = matchAid(cards, signature.aids)
        if (aidMatch != null) return CardLookupResult.Exact(aidMatch, CardMatchReason.AID)

        // 2. Probed NTAG family — disambiguates the crowded 0x0044 / 0x00 pair.
        val ntagMatch = matchNtag(cards, signature.ntagType)
        if (ntagMatch != null) return CardLookupResult.Exact(ntagMatch, CardMatchReason.NTAG)

        val atqa = signature.atqa?.let { normalizeHex(it) }
        val sak = signature.sak?.let { normalizeHex(it) }
        if (atqa.isNullOrEmpty() && sak.isNullOrEmpty()) return CardLookupResult.Unknown

        // 3. ATQA + SAK together — exact only when a single card owns the pair.
        if (!atqa.isNullOrEmpty() && !sak.isNullOrEmpty()) {
            val pair = cards.filter { card ->
                cardAtqaMatches(card, atqa) && cardSakMatches(card, sak)
            }
            if (pair.size == 1) {
                return CardLookupResult.Exact(pair.single(), CardMatchReason.ATQA_SAK)
            }
            if (pair.isNotEmpty()) {
                return CardLookupResult.Candidates(
                    pair.map { CardCandidate(it, CardMatchReason.ATQA_SAK) }
                )
            }
        }

        // 4. One identifier only — candidates, never a guess.
        if (!atqa.isNullOrEmpty()) {
            val byAtqa = cards.filter { cardAtqaMatches(it, atqa) }
            if (byAtqa.isNotEmpty()) {
                return CardLookupResult.Candidates(
                    byAtqa.map { CardCandidate(it, CardMatchReason.ATQA) }
                )
            }
        }
        if (!sak.isNullOrEmpty()) {
            val bySak = cards.filter { cardSakMatches(it, sak) }
            if (bySak.isNotEmpty()) {
                return CardLookupResult.Candidates(
                    bySak.map { CardCandidate(it, CardMatchReason.SAK) }
                )
            }
        }
        return CardLookupResult.Unknown
    }

    private fun matchAid(cards: List<NfcCard>, aids: List<String>): NfcCard? {
        val scanned = aids.mapNotNull { normalizeHex(it).takeIf { hex -> hex.isNotEmpty() } }
        if (scanned.isEmpty()) return null
        return cards.firstOrNull { card ->
            val cardAid = normalizeHex(card.aid)
            cardAid.isNotEmpty() && scanned.any { aid ->
                aid.startsWith(cardAid) || cardAid.startsWith(aid)
            }
        }
    }

    private fun matchNtag(cards: List<NfcCard>, ntagType: String?): NfcCard? {
        val type = ntagType?.trim().orEmpty()
        if (type.isEmpty()) return null
        val compact = type.replace(" ", "").uppercase()
        return cards.firstOrNull { card ->
            card.id.replace("_", "").equals(compact, ignoreCase = true) ||
                card.name.replace(" ", "").equals(compact, ignoreCase = true)
        }
    }

    private fun cardAtqaMatches(card: NfcCard, atqa: String): Boolean {
        val cardAtqa = normalizeHex(card.atqa)
        if (cardAtqa.isEmpty()) return false
        return cardAtqa == atqa || byteSwapped(cardAtqa) == atqa || byteSwapped(atqa) == cardAtqa
    }

    private fun cardSakMatches(card: NfcCard, sak: String): Boolean {
        if (card.sak.isBlank()) return false
        // Some cards list several SAKs, e.g. "0x08 / 0x18".
        return card.sak.split('/').any { normalizeHex(it) == sak }
    }

    /**
     * "0x0004", "00 04" and "0004" all become "0004". Byte order is *not*
     * forced here: Android reports ATQA least-significant byte first while the
     * database stores the conventional "0x0004" form, so [cardAtqaMatches]
     * compares both orders.
     */
    fun normalizeHex(raw: String): String =
        raw.trim().removePrefix("0x").removePrefix("0X")
            .replace(" ", "").uppercase()

    private fun byteSwapped(hex: String): String {
        if (hex.length != 4) return hex
        return hex.substring(2, 4) + hex.substring(0, 2)
    }
}

/** The identifiers [NfcTagAnalyzer] stored for a scan, as a lookup signature. */
fun NfcScanEntity.toCardSignature(): ScannedCardSignature = ScannedCardSignature(
    atqa = atqaHex,
    sak = sakHex,
    aids = aidsCsv.orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() },
    ntagType = ntagType,
)
