package com.droid.dolphy.qr

/**
 * Pure parsing logic for batch QR generation.
 *
 * One QR code per line of the input text: blank lines are dropped, surrounding
 * whitespace is trimmed, and identical lines collapse to a single entry so a
 * pasted list never creates the same code twice. Generation is capped so a
 * huge paste cannot flood the history.
 */
object QrBatchParser {

    /** Maximum number of QR codes generated from one batch. */
    const val MAX_ENTRIES = 50

    /** Display names in the history are cut to this many characters. */
    const val DISPLAY_NAME_MAX_LENGTH = 40

    /**
     * Parses [raw] into the ordered, de-duplicated list of contents to encode.
     * Returns an empty list when the input has no non-blank line.
     */
    fun parse(raw: String): List<String> {
        val entries = LinkedHashSet<String>()
        for (line in raw.lines()) {
            val entry = line.trim()
            if (entry.isNotEmpty()) {
                entries.add(entry)
            }
            if (entries.size >= MAX_ENTRIES) break
        }
        return entries.toList()
    }

    /** Number of non-blank lines in [raw], before de-duplication and capping. */
    fun nonBlankLineCount(raw: String): Int = raw.lines().count { it.isNotBlank() }

    /**
     * Short name shown for a generated code in the history: the content itself,
     * truncated with an ellipsis when it is longer than [DISPLAY_NAME_MAX_LENGTH].
     */
    fun displayName(content: String): String {
        val trimmed = content.trim()
        return if (trimmed.length <= DISPLAY_NAME_MAX_LENGTH) {
            trimmed
        } else {
            trimmed.take(DISPLAY_NAME_MAX_LENGTH) + "…"
        }
    }
}
