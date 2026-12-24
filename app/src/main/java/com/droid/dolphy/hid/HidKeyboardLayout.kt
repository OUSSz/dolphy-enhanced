package com.droid.dolphy.hid

import android.content.SharedPreferences
import androidx.annotation.StringRes
import com.droid.dolphy.R

/**
 * One physical key press: the HID usage-code name (see [keyCodes]) plus the
 * modifiers to hold while pressing it.
 *
 * [deadKey] marks a dead accent key (AZERTY `^` / `¨`, QWERTZ `^` / `´` /
 * `` ` ``): the host only emits the character once another key follows, so
 * typing sends a space right after it to produce the accent on its own.
 */
data class HidKeyStroke(
    val key: String,
    val modifiers: List<String> = emptyList(),
    val deadKey: Boolean = false,
)

/** One key of the on-screen keyboard: the HID key to send and its label. */
data class HidKeyLabel(val key: String, val label: String)

private fun plain(key: String) = HidKeyStroke(key)
private fun shift(key: String) = HidKeyStroke(key, listOf("MOD_LSHIFT"))
private fun altGr(key: String) = HidKeyStroke(key, listOf("MOD_RALT"))
private fun dead(key: String, shifted: Boolean = false) =
    HidKeyStroke(key, if (shifted) listOf("MOD_LSHIFT") else emptyList(), deadKey = true)

/** US QWERTY: what [DuckyUtils] assumed for every host before layouts. */
private val qwertyStrokes: Map<Char, HidKeyStroke> = buildMap {
    put(' ', plain("SPACE"))
    put('\n', plain("ENTER"))
    for (c in 'a'..'z') put(c, plain(c.uppercaseChar().toString()))
    for (c in 'A'..'Z') put(c, shift(c.toString()))
    for (c in '0'..'9') put(c, plain(c.toString()))
    put('-', plain("MINUS"))
    put('_', shift("MINUS"))
    put('=', plain("EQUAL"))
    put('+', shift("EQUAL"))
    put('.', plain("DOT"))
    put(',', plain("COMMA"))
    put('/', plain("SLASH"))
    put(':', shift("SEMICOLON"))
    put(';', plain("SEMICOLON"))
    put('\\', plain("BACKSLASH"))
    put('|', shift("BACKSLASH"))
    put('"', shift("APOSTROPHE"))
    put('\'', plain("APOSTROPHE"))
    put('`', plain("GRAVE"))
    put('~', shift("GRAVE"))
    put('[', plain("LEFTBRACE"))
    put(']', plain("RIGHTBRACE"))
    put('{', shift("LEFTBRACE"))
    put('}', shift("RIGHTBRACE"))
    put('<', shift("COMMA"))
    put('>', shift("DOT"))
    put('(', shift("9"))
    put(')', shift("0"))
    put('!', shift("1"))
    put('?', shift("SLASH"))
    put('@', shift("2"))
    put('#', shift("3"))
    put('$', shift("4"))
    put('%', shift("5"))
    put('^', shift("6"))
    put('&', shift("7"))
    put('*', shift("8"))
}

/**
 * French AZERTY. Letters move (Q prints A, W prints Z, A prints Q, Z prints
 * W, M prints `,` and the `;` key prints M), digits need Shift, accented
 * letters are single keys, and `@ # { [ | \ ~ ] } €` live on the AltGr layer.
 * Uppercase accented letters are not typeable on classic AZERTY without Caps
 * Lock, so they map to null.
 */
private val azertyStrokes: Map<Char, HidKeyStroke> = buildMap {
    put(' ', plain("SPACE"))
    put('\n', plain("ENTER"))
    val letters = mapOf(
        'a' to "Q", 'b' to "B", 'c' to "C", 'd' to "D", 'e' to "E",
        'f' to "F", 'g' to "G", 'h' to "H", 'i' to "I", 'j' to "J",
        'k' to "K", 'l' to "L", 'm' to "SEMICOLON", 'n' to "N", 'o' to "O",
        'p' to "P", 'q' to "A", 'r' to "R", 's' to "S", 't' to "T",
        'u' to "U", 'v' to "V", 'w' to "Z", 'x' to "X", 'y' to "Y", 'z' to "W",
    )
    letters.forEach { (ch, key) ->
        put(ch, plain(key))
        put(ch.uppercaseChar(), shift(key))
    }
    put('é', plain("2"))
    put('è', plain("7"))
    put('à', plain("0"))
    put('ç', plain("9"))
    put('ù', plain("APOSTROPHE"))
    // Digits need Shift; the unshifted row is & é " ' ( - è _ ç à.
    for (c in '0'..'9') put(c, shift(c.toString()))
    put('&', plain("1"))
    put('"', plain("3"))
    put('\'', plain("4"))
    put('(', plain("5"))
    put('-', plain("6"))
    put('_', plain("8"))
    put(')', plain("MINUS"))
    put('=', plain("EQUAL"))
    put('+', shift("EQUAL"))
    put('°', shift("MINUS"))
    put(',', plain("M"))
    put('?', shift("M"))
    put(';', plain("COMMA"))
    put('.', shift("COMMA"))
    put(':', plain("DOT"))
    put('/', shift("DOT"))
    put('!', plain("SLASH"))
    put('§', shift("SLASH"))
    put('$', plain("RIGHTBRACE"))
    put('£', shift("RIGHTBRACE"))
    put('*', plain("BACKSLASH"))
    put('µ', shift("BACKSLASH"))
    put('%', shift("APOSTROPHE"))
    put('²', plain("GRAVE"))
    put('^', dead("LEFTBRACE"))
    put('¨', dead("LEFTBRACE", shifted = true))
    // < > live on the extra ISO key between Left Shift and W (usage 0x64).
    put('<', plain("NONUSBACKSLASH"))
    put('>', shift("NONUSBACKSLASH"))
    // AltGr (right Alt) third level.
    put('@', altGr("0"))
    put('#', altGr("3"))
    put('{', altGr("4"))
    put('[', altGr("5"))
    put('|', altGr("6"))
    put('`', altGr("7"))
    put('\\', altGr("8"))
    put('~', altGr("2"))
    put(']', altGr("MINUS"))
    put('}', altGr("EQUAL"))
    put('€', altGr("E"))
}

/**
 * German QWERTZ. Y and Z swap, umlauts and ß are single keys, and
 * `@ € µ { [ ] } \ ~ ² ³ |` live on the AltGr layer.
 */
private val qwertzStrokes: Map<Char, HidKeyStroke> = buildMap {
    put(' ', plain("SPACE"))
    put('\n', plain("ENTER"))
    val letters = mapOf(
        'a' to "A", 'b' to "B", 'c' to "C", 'd' to "D", 'e' to "E",
        'f' to "F", 'g' to "G", 'h' to "H", 'i' to "I", 'j' to "J",
        'k' to "K", 'l' to "L", 'm' to "M", 'n' to "N", 'o' to "O",
        'p' to "P", 'q' to "Q", 'r' to "R", 's' to "S", 't' to "T",
        'u' to "U", 'v' to "V", 'w' to "W", 'x' to "X", 'y' to "Z", 'z' to "Y",
    )
    letters.forEach { (ch, key) ->
        put(ch, plain(key))
        put(ch.uppercaseChar(), shift(key))
    }
    put('ä', plain("APOSTROPHE"))
    put('Ä', shift("APOSTROPHE"))
    put('ö', plain("SEMICOLON"))
    put('Ö', shift("SEMICOLON"))
    put('ü', plain("LEFTBRACE"))
    put('Ü', shift("LEFTBRACE"))
    put('ß', plain("MINUS"))
    for (c in '0'..'9') put(c, plain(c.toString()))
    put('!', shift("1"))
    put('"', shift("2"))
    put('§', shift("3"))
    put('$', shift("4"))
    put('%', shift("5"))
    put('&', shift("6"))
    put('/', shift("7"))
    put('(', shift("8"))
    put(')', shift("9"))
    put('=', shift("0"))
    put('?', shift("MINUS"))
    put(',', plain("COMMA"))
    put(';', shift("COMMA"))
    put('.', plain("DOT"))
    put(':', shift("DOT"))
    put('-', plain("SLASH"))
    put('_', shift("SLASH"))
    put('+', plain("RIGHTBRACE"))
    put('*', shift("RIGHTBRACE"))
    put('#', plain("BACKSLASH"))
    put('\'', shift("BACKSLASH"))
    put('^', dead("GRAVE"))
    put('°', shift("GRAVE"))
    put('´', dead("EQUAL"))
    put('`', dead("EQUAL", shifted = true))
    put('<', plain("NONUSBACKSLASH"))
    put('>', shift("NONUSBACKSLASH"))
    put('@', altGr("Q"))
    put('€', altGr("E"))
    put('µ', altGr("M"))
    put('{', altGr("7"))
    put('[', altGr("8"))
    put(']', altGr("9"))
    put('}', altGr("0"))
    put('\\', altGr("MINUS"))
    put('~', altGr("RIGHTBRACE"))
    put('|', altGr("NONUSBACKSLASH"))
    put('²', altGr("2"))
    put('³', altGr("3"))
}

/**
 * The keyboard layout of the target machine. HID sends physical usage codes;
 * the host turns them into characters using its own layout, so typing a given
 * character needs a different usage code (and modifiers) per layout.
 */
enum class HidKeyboardLayout(val id: String, @StringRes val labelRes: Int) {
    QWERTY("qwerty", R.string.hid_layout_qwerty),
    AZERTY("azerty", R.string.hid_layout_azerty),
    QWERTZ("qwertz", R.string.hid_layout_qwertz);

    /** The keystroke that types [ch] on a host using this layout, or null if
        the character cannot be typed on this layout. */
    fun strokeFor(ch: Char): HidKeyStroke? = when (this) {
        QWERTY -> qwertyStrokes[ch]
        AZERTY -> azertyStrokes[ch]
        QWERTZ -> qwertzStrokes[ch]
    }

    /** Number row of the on-screen keyboard: ` (or layout equivalent), 1-0, -, =. */
    fun numberRow(): List<HidKeyLabel> = when (this) {
        QWERTY -> listOf(
            HidKeyLabel("GRAVE", "~\n`"),
            HidKeyLabel("1", "!\n1"),
            HidKeyLabel("2", "@\n2"),
            HidKeyLabel("3", "#\n3"),
            HidKeyLabel("4", "$\n4"),
            HidKeyLabel("5", "%\n5"),
            HidKeyLabel("6", "^\n6"),
            HidKeyLabel("7", "&\n7"),
            HidKeyLabel("8", "*\n8"),
            HidKeyLabel("9", "(\n9"),
            HidKeyLabel("0", ")\n0"),
            HidKeyLabel("MINUS", "_\n-"),
            HidKeyLabel("EQUAL", "+\n="),
        )
        AZERTY -> listOf(
            HidKeyLabel("GRAVE", "²"),
            HidKeyLabel("1", "&\n1"),
            HidKeyLabel("2", "é\n2"),
            HidKeyLabel("3", "\"\n3"),
            HidKeyLabel("4", "'\n4"),
            HidKeyLabel("5", "(\n5"),
            HidKeyLabel("6", "-\n6"),
            HidKeyLabel("7", "è\n7"),
            HidKeyLabel("8", "_\n8"),
            HidKeyLabel("9", "ç\n9"),
            HidKeyLabel("0", "à\n0"),
            HidKeyLabel("MINUS", ")\n°"),
            HidKeyLabel("EQUAL", "=\n+"),
        )
        QWERTZ -> listOf(
            HidKeyLabel("GRAVE", "^\n°"),
            HidKeyLabel("1", "!\n1"),
            HidKeyLabel("2", "\"\n2"),
            HidKeyLabel("3", "§\n3"),
            HidKeyLabel("4", "$\n4"),
            HidKeyLabel("5", "%\n5"),
            HidKeyLabel("6", "&\n6"),
            HidKeyLabel("7", "/\n7"),
            HidKeyLabel("8", "(\n8"),
            HidKeyLabel("9", ")\n9"),
            HidKeyLabel("0", "=\n0"),
            HidKeyLabel("MINUS", "ß\n?"),
            HidKeyLabel("EQUAL", "´\n`"),
        )
    }

    /** Q row of the on-screen keyboard, including [ ] \\ (or layout equivalents). */
    fun topLetterRow(): List<HidKeyLabel> = when (this) {
        QWERTY -> listOf(
            HidKeyLabel("Q", "Q"),
            HidKeyLabel("W", "W"),
            HidKeyLabel("E", "E"),
            HidKeyLabel("R", "R"),
            HidKeyLabel("T", "T"),
            HidKeyLabel("Y", "Y"),
            HidKeyLabel("U", "U"),
            HidKeyLabel("I", "I"),
            HidKeyLabel("O", "O"),
            HidKeyLabel("P", "P"),
            HidKeyLabel("LEFTBRACE", "{\n["),
            HidKeyLabel("RIGHTBRACE", "}\n]"),
            HidKeyLabel("BACKSLASH", "|\n\\"),
        )
        AZERTY -> listOf(
            HidKeyLabel("Q", "A"),
            HidKeyLabel("W", "Z"),
            HidKeyLabel("E", "E"),
            HidKeyLabel("R", "R"),
            HidKeyLabel("T", "T"),
            HidKeyLabel("Y", "Y"),
            HidKeyLabel("U", "U"),
            HidKeyLabel("I", "I"),
            HidKeyLabel("O", "O"),
            HidKeyLabel("P", "P"),
            HidKeyLabel("LEFTBRACE", "^\n¨"),
            HidKeyLabel("RIGHTBRACE", "$\n£"),
            HidKeyLabel("BACKSLASH", "*\nµ"),
        )
        QWERTZ -> listOf(
            HidKeyLabel("Q", "Q"),
            HidKeyLabel("W", "W"),
            HidKeyLabel("E", "E"),
            HidKeyLabel("R", "R"),
            HidKeyLabel("T", "T"),
            HidKeyLabel("Z", "Y"),
            HidKeyLabel("Y", "Z"),
            HidKeyLabel("U", "U"),
            HidKeyLabel("I", "I"),
            HidKeyLabel("O", "O"),
            HidKeyLabel("P", "P"),
            HidKeyLabel("LEFTBRACE", "ü\nÜ"),
            HidKeyLabel("RIGHTBRACE", "+\n*"),
            HidKeyLabel("BACKSLASH", "#\n'"),
        )
    }

    /** A row of the on-screen keyboard, including ; ' (or layout equivalents). */
    fun homeLetterRow(): List<HidKeyLabel> = when (this) {
        QWERTY -> listOf(
            HidKeyLabel("A", "A"),
            HidKeyLabel("S", "S"),
            HidKeyLabel("D", "D"),
            HidKeyLabel("F", "F"),
            HidKeyLabel("G", "G"),
            HidKeyLabel("H", "H"),
            HidKeyLabel("J", "J"),
            HidKeyLabel("K", "K"),
            HidKeyLabel("L", "L"),
            HidKeyLabel("SEMICOLON", ":\n;"),
            HidKeyLabel("APOSTROPHE", "\"\n'"),
        )
        AZERTY -> listOf(
            HidKeyLabel("A", "Q"),
            HidKeyLabel("S", "S"),
            HidKeyLabel("D", "D"),
            HidKeyLabel("F", "F"),
            HidKeyLabel("G", "G"),
            HidKeyLabel("H", "H"),
            HidKeyLabel("J", "J"),
            HidKeyLabel("K", "K"),
            HidKeyLabel("L", "L"),
            HidKeyLabel("SEMICOLON", "M"),
            HidKeyLabel("APOSTROPHE", "ù\n%"),
        )
        QWERTZ -> listOf(
            HidKeyLabel("A", "A"),
            HidKeyLabel("S", "S"),
            HidKeyLabel("D", "D"),
            HidKeyLabel("F", "F"),
            HidKeyLabel("G", "G"),
            HidKeyLabel("H", "H"),
            HidKeyLabel("J", "J"),
            HidKeyLabel("K", "K"),
            HidKeyLabel("L", "L"),
            HidKeyLabel("SEMICOLON", "ö\nÖ"),
            HidKeyLabel("APOSTROPHE", "ä\nÄ"),
        )
    }

    /** Z row of the on-screen keyboard, including , . / (or layout equivalents). */
    fun bottomLetterRow(): List<HidKeyLabel> = when (this) {
        QWERTY -> listOf(
            HidKeyLabel("Z", "Z"),
            HidKeyLabel("X", "X"),
            HidKeyLabel("C", "C"),
            HidKeyLabel("V", "V"),
            HidKeyLabel("B", "B"),
            HidKeyLabel("N", "N"),
            HidKeyLabel("M", "M"),
            HidKeyLabel("COMMA", "<\n,"),
            HidKeyLabel("DOT", ">\n."),
            HidKeyLabel("SLASH", "?\n/"),
        )
        AZERTY -> listOf(
            HidKeyLabel("Z", "W"),
            HidKeyLabel("X", "X"),
            HidKeyLabel("C", "C"),
            HidKeyLabel("V", "V"),
            HidKeyLabel("B", "B"),
            HidKeyLabel("N", "N"),
            HidKeyLabel("M", ",\n?"),
            HidKeyLabel("COMMA", ";\n."),
            HidKeyLabel("DOT", ":\n/"),
            HidKeyLabel("SLASH", "!\n§"),
        )
        QWERTZ -> listOf(
            HidKeyLabel("Y", "Z"),
            HidKeyLabel("X", "X"),
            HidKeyLabel("C", "C"),
            HidKeyLabel("V", "V"),
            HidKeyLabel("B", "B"),
            HidKeyLabel("N", "N"),
            HidKeyLabel("M", "M"),
            HidKeyLabel("COMMA", ",\n;"),
            HidKeyLabel("DOT", ".\n:"),
            HidKeyLabel("SLASH", "-\n_"),
        )
    }

    companion object {
        const val PREFS_KEY = "hid_keyboard_layout"

        fun fromId(id: String?): HidKeyboardLayout =
            entries.find { it.id == id } ?: QWERTY

        fun load(prefs: SharedPreferences): HidKeyboardLayout =
            fromId(prefs.getString(PREFS_KEY, null))

        fun save(prefs: SharedPreferences, layout: HidKeyboardLayout) {
            prefs.edit().putString(PREFS_KEY, layout.id).apply()
        }
    }
}
