package com.droid.dolphy.hid

import com.droid.dolphy.InMemorySharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HidKeyboardLayoutTest {

    private val qwerty = HidKeyboardLayout.QWERTY
    private val azerty = HidKeyboardLayout.AZERTY
    private val qwertz = HidKeyboardLayout.QWERTZ

    private fun stroke(layout: HidKeyboardLayout, ch: Char): HidKeyStroke? =
        layout.strokeFor(ch)

    @Test
    fun `qwerty letters and shifted capitals use the same physical keys`() {
        assertEquals(HidKeyStroke("A"), stroke(qwerty, 'a'))
        assertEquals(HidKeyStroke("A", listOf("MOD_LSHIFT")), stroke(qwerty, 'A'))
        assertEquals(HidKeyStroke("Z"), stroke(qwerty, 'z'))
        assertEquals(HidKeyStroke("1"), stroke(qwerty, '1'))
        assertEquals(HidKeyStroke("SPACE"), stroke(qwerty, ' '))
        assertEquals(HidKeyStroke("ENTER"), stroke(qwerty, '\n'))
    }

    @Test
    fun `qwerty punctuation matches the historical typeText mapping`() {
        assertEquals(HidKeyStroke("MINUS"), stroke(qwerty, '-'))
        assertEquals(HidKeyStroke("MINUS", listOf("MOD_LSHIFT")), stroke(qwerty, '_'))
        assertEquals(HidKeyStroke("EQUAL"), stroke(qwerty, '='))
        assertEquals(HidKeyStroke("SEMICOLON", listOf("MOD_LSHIFT")), stroke(qwerty, ':'))
        assertEquals(HidKeyStroke("APOSTROPHE", listOf("MOD_LSHIFT")), stroke(qwerty, '"'))
        assertEquals(HidKeyStroke("9", listOf("MOD_LSHIFT")), stroke(qwerty, '('))
        assertEquals(HidKeyStroke("1", listOf("MOD_LSHIFT")), stroke(qwerty, '!'))
        assertEquals(HidKeyStroke("2", listOf("MOD_LSHIFT")), stroke(qwerty, '@'))
        assertEquals(HidKeyStroke("6", listOf("MOD_LSHIFT")), stroke(qwerty, '^'))
    }

    @Test
    fun `qwerty also covers brackets braces angle and backtick`() {
        assertEquals(HidKeyStroke("LEFTBRACE"), stroke(qwerty, '['))
        assertEquals(HidKeyStroke("LEFTBRACE", listOf("MOD_LSHIFT")), stroke(qwerty, '{'))
        assertEquals(HidKeyStroke("RIGHTBRACE"), stroke(qwerty, ']'))
        assertEquals(HidKeyStroke("COMMA", listOf("MOD_LSHIFT")), stroke(qwerty, '<'))
        assertEquals(HidKeyStroke("DOT", listOf("MOD_LSHIFT")), stroke(qwerty, '>'))
        assertEquals(HidKeyStroke("GRAVE"), stroke(qwerty, '`'))
        assertEquals(HidKeyStroke("GRAVE", listOf("MOD_LSHIFT")), stroke(qwerty, '~'))
        assertEquals(HidKeyStroke("BACKSLASH", listOf("MOD_LSHIFT")), stroke(qwerty, '|'))
    }

    @Test
    fun `azerty swaps the home row letters`() {
        // Physical Q prints A, physical A prints Q, physical W prints Z,
        // physical Z prints W, the semicolon key prints M.
        assertEquals(HidKeyStroke("Q"), stroke(azerty, 'a'))
        assertEquals(HidKeyStroke("Q", listOf("MOD_LSHIFT")), stroke(azerty, 'A'))
        assertEquals(HidKeyStroke("A"), stroke(azerty, 'q'))
        assertEquals(HidKeyStroke("W"), stroke(azerty, 'z'))
        assertEquals(HidKeyStroke("Z"), stroke(azerty, 'w'))
        assertEquals(HidKeyStroke("SEMICOLON"), stroke(azerty, 'm'))
        assertEquals(HidKeyStroke("SEMICOLON", listOf("MOD_LSHIFT")), stroke(azerty, 'M'))
        // Letters that do not move stay on their QWERTY keys.
        assertEquals(HidKeyStroke("E"), stroke(azerty, 'e'))
        assertEquals(HidKeyStroke("S"), stroke(azerty, 's'))
    }

    @Test
    fun `azerty digits need shift and accented letters are single keys`() {
        assertEquals(HidKeyStroke("1", listOf("MOD_LSHIFT")), stroke(azerty, '1'))
        assertEquals(HidKeyStroke("0", listOf("MOD_LSHIFT")), stroke(azerty, '0'))
        assertEquals(HidKeyStroke("1"), stroke(azerty, '&'))
        assertEquals(HidKeyStroke("2"), stroke(azerty, 'é'))
        assertEquals(HidKeyStroke("7"), stroke(azerty, 'è'))
        assertEquals(HidKeyStroke("0"), stroke(azerty, 'à'))
        assertEquals(HidKeyStroke("9"), stroke(azerty, 'ç'))
        assertEquals(HidKeyStroke("APOSTROPHE"), stroke(azerty, 'ù'))
        assertEquals(HidKeyStroke("M"), stroke(azerty, ','))
        assertEquals(HidKeyStroke("M", listOf("MOD_LSHIFT")), stroke(azerty, '?'))
        assertEquals(HidKeyStroke("COMMA"), stroke(azerty, ';'))
        assertEquals(HidKeyStroke("DOT"), stroke(azerty, ':'))
        assertEquals(HidKeyStroke("SLASH"), stroke(azerty, '!'))
    }

    @Test
    fun `azerty altgr layer and dead keys`() {
        assertEquals(HidKeyStroke("0", listOf("MOD_RALT")), stroke(azerty, '@'))
        assertEquals(HidKeyStroke("E", listOf("MOD_RALT")), stroke(azerty, '€'))
        assertEquals(HidKeyStroke("3", listOf("MOD_RALT")), stroke(azerty, '#'))
        assertEquals(HidKeyStroke("5", listOf("MOD_RALT")), stroke(azerty, '['))
        assertEquals(HidKeyStroke("MINUS", listOf("MOD_RALT")), stroke(azerty, ']'))
        val circumflex = stroke(azerty, '^')
        assertEquals(HidKeyStroke("LEFTBRACE", deadKey = true), circumflex)
        assertTrue(circumflex!!.deadKey)
        assertEquals(HidKeyStroke("NONUSBACKSLASH"), stroke(azerty, '<'))
        assertEquals(HidKeyStroke("NONUSBACKSLASH", listOf("MOD_LSHIFT")), stroke(azerty, '>'))
    }

    @Test
    fun `azerty uppercase accented letters are not typeable`() {
        // Classic AZERTY needs Caps Lock for É È À Ç Ù; they map to null
        // instead of sending a wrong key.
        assertNull(stroke(azerty, 'É'))
        assertNull(stroke(azerty, 'È'))
        assertNull(stroke(azerty, 'À'))
        assertNull(stroke(azerty, 'Ç'))
    }

    @Test
    fun `qwertz swaps y and z and types umlauts directly`() {
        assertEquals(HidKeyStroke("Z"), stroke(qwertz, 'y'))
        assertEquals(HidKeyStroke("Y"), stroke(qwertz, 'z'))
        assertEquals(HidKeyStroke("Z", listOf("MOD_LSHIFT")), stroke(qwertz, 'Y'))
        assertEquals(HidKeyStroke("APOSTROPHE"), stroke(qwertz, 'ä'))
        assertEquals(HidKeyStroke("APOSTROPHE", listOf("MOD_LSHIFT")), stroke(qwertz, 'Ä'))
        assertEquals(HidKeyStroke("SEMICOLON"), stroke(qwertz, 'ö'))
        assertEquals(HidKeyStroke("LEFTBRACE"), stroke(qwertz, 'ü'))
        assertEquals(HidKeyStroke("LEFTBRACE", listOf("MOD_LSHIFT")), stroke(qwertz, 'Ü'))
        assertEquals(HidKeyStroke("MINUS"), stroke(qwertz, 'ß'))
    }

    @Test
    fun `qwertz punctuation differs from qwerty`() {
        assertEquals(HidKeyStroke("7", listOf("MOD_LSHIFT")), stroke(qwertz, '/'))
        assertEquals(HidKeyStroke("MINUS", listOf("MOD_LSHIFT")), stroke(qwertz, '?'))
        assertEquals(HidKeyStroke("SLASH"), stroke(qwertz, '-'))
        assertEquals(HidKeyStroke("SLASH", listOf("MOD_LSHIFT")), stroke(qwertz, '_'))
        assertEquals(HidKeyStroke("RIGHTBRACE"), stroke(qwertz, '+'))
        assertEquals(HidKeyStroke("BACKSLASH"), stroke(qwertz, '#'))
        assertEquals(HidKeyStroke("COMMA", listOf("MOD_LSHIFT")), stroke(qwertz, ';'))
        assertEquals(HidKeyStroke("DOT", listOf("MOD_LSHIFT")), stroke(qwertz, ':'))
        assertEquals(HidKeyStroke("Q", listOf("MOD_RALT")), stroke(qwertz, '@'))
        assertEquals(HidKeyStroke("E", listOf("MOD_RALT")), stroke(qwertz, '€'))
        assertEquals(HidKeyStroke("7", listOf("MOD_RALT")), stroke(qwertz, '{'))
        assertEquals(HidKeyStroke("MINUS", listOf("MOD_RALT")), stroke(qwertz, '\\'))
        assertTrue(stroke(qwertz, '^')!!.deadKey)
        assertTrue(stroke(qwertz, '´')!!.deadKey)
        assertFalse(stroke(qwertz, '°')!!.deadKey)
    }

    @Test
    fun `characters no layout can type return null`() {
        assertNull(stroke(qwerty, '€'))
        assertNull(stroke(qwerty, 'ñ'))
        assertNull(stroke(azerty, 'ñ'))
        assertNull(stroke(qwertz, 'ñ'))
        assertNull(stroke(qwerty, 'Ω'))
    }

    @Test
    fun `on-screen keyboard rows are labelled per layout`() {
        // AZERTY top row starts with A (physical Q key) and Z (physical W).
        val azertyTop = azerty.topLetterRow()
        assertEquals(HidKeyLabel("Q", "A"), azertyTop[0])
        assertEquals(HidKeyLabel("W", "Z"), azertyTop[1])
        assertEquals(HidKeyLabel("LEFTBRACE", "^\n¨"), azertyTop[10])
        // QWERTZ top row swaps Y and Z labels; home row ends with ö and ä.
        val qwertzTop = qwertz.topLetterRow()
        assertEquals(HidKeyLabel("Z", "Y"), qwertzTop[5])
        assertEquals(HidKeyLabel("Y", "Z"), qwertzTop[6])
        val qwertzHome = qwertz.homeLetterRow()
        assertEquals(HidKeyLabel("SEMICOLON", "ö\nÖ"), qwertzHome[9])
        assertEquals(HidKeyLabel("APOSTROPHE", "ä\nÄ"), qwertzHome[10])
        // QWERTY rows are unchanged from the historical keyboard.
        assertEquals(HidKeyLabel("GRAVE", "~\n`"), qwerty.numberRow()[0])
        assertEquals(HidKeyLabel("1", "!\n1"), qwerty.numberRow()[1])
        assertEquals(HidKeyLabel("Q", "Q"), qwerty.topLetterRow()[0])
        assertEquals(HidKeyLabel("SEMICOLON", ":\n;"), qwerty.homeLetterRow()[9])
    }

    @Test
    fun `fromId falls back to qwerty for unknown ids`() {
        assertEquals(HidKeyboardLayout.QWERTY, HidKeyboardLayout.fromId(null))
        assertEquals(HidKeyboardLayout.QWERTY, HidKeyboardLayout.fromId("dvorak"))
        assertEquals(HidKeyboardLayout.AZERTY, HidKeyboardLayout.fromId("azerty"))
        assertEquals(HidKeyboardLayout.QWERTZ, HidKeyboardLayout.fromId("qwertz"))
    }

    @Test
    fun `layout choice round-trips through shared preferences`() {
        val prefs = InMemorySharedPreferences()
        assertEquals(HidKeyboardLayout.QWERTY, HidKeyboardLayout.load(prefs))
        HidKeyboardLayout.save(prefs, HidKeyboardLayout.AZERTY)
        assertEquals(HidKeyboardLayout.AZERTY, HidKeyboardLayout.load(prefs))
        HidKeyboardLayout.save(prefs, HidKeyboardLayout.QWERTZ)
        assertEquals(HidKeyboardLayout.QWERTZ, HidKeyboardLayout.load(prefs))
        prefs.edit().putString(HidKeyboardLayout.PREFS_KEY, "bogus").apply()
        assertEquals(HidKeyboardLayout.QWERTY, HidKeyboardLayout.load(prefs))
    }
}
