package com.droid.dolphy.qr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QrBatchParserTest {

    @Test
    fun `blank lines are dropped and entries are trimmed`() {
        assertEquals(
            listOf("https://example.com", "hello"),
            QrBatchParser.parse("\n  https://example.com  \n\nhello\n   \n"),
        )
    }

    @Test
    fun `duplicate lines collapse to one entry in first-seen order`() {
        assertEquals(
            listOf("one", "two"),
            QrBatchParser.parse("one\ntwo\none\ntwo\none"),
        )
    }

    @Test
    fun `empty and whitespace-only input parses to nothing`() {
        assertEquals(emptyList<String>(), QrBatchParser.parse(""))
        assertEquals(emptyList<String>(), QrBatchParser.parse("  \n\n   \n"))
    }

    @Test
    fun `generation is capped at MAX_ENTRIES`() {
        val raw = (1..80).joinToString("\n") { "line-$it" }
        val entries = QrBatchParser.parse(raw)
        assertEquals(QrBatchParser.MAX_ENTRIES, entries.size)
        assertEquals("line-1", entries.first())
        assertEquals("line-${QrBatchParser.MAX_ENTRIES}", entries.last())
        assertEquals(80, QrBatchParser.nonBlankLineCount(raw))
    }

    @Test
    fun `nonBlankLineCount ignores blank lines`() {
        assertEquals(2, QrBatchParser.nonBlankLineCount("a\n\n  \nb\n"))
    }

    @Test
    fun `short content is used as-is for the display name`() {
        assertEquals("https://example.com", QrBatchParser.displayName("https://example.com"))
        assertEquals("hello", QrBatchParser.displayName("  hello  "))
    }

    @Test
    fun `long content is truncated with an ellipsis`() {
        val content = "https://example.com/a/very/long/path/that/keeps/going/on"
        val name = QrBatchParser.displayName(content)
        assertEquals(QrBatchParser.DISPLAY_NAME_MAX_LENGTH + 1, name.length)
        assertTrue(name.endsWith("…"))
        assertTrue(content.startsWith(name.dropLast(1)))
    }
}
