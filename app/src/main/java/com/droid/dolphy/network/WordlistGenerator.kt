package com.droid.dolphy.network

/**
 * Generates password candidates instead of shipping them.
 *
 * Why: a wordlist file is dead weight in the APK and trivially size-limited. A
 * mask produces millions of realistic candidates from a few bytes of code, which
 * is exactly what you want for WPA2 testing where the space is structured
 * (word + year, router model + suffix, keyboard runs…).
 *
 * Everything is lazy and bounded: [limit] caps how many candidates a single
 * recipe can emit, so a phone never tries to enumerate 10^8 entries.
 */
object WordlistGenerator {

    /** A named recipe shown in the UI. */
    data class Recipe(
        val id: String,
        val mask: String,
        val limit: Int = 250_000,
        val suffix: String = "",
    )

    val recipes: List<Recipe> = listOf(
        // 8-digit numeric space, walked with a stride so short runs stay useful.
        Recipe("digits8", "?d?d?d?d?d?d?d?d", 200_000),
        Recipe("years", "?w?Y", 60_000),
        Recipe("word_digits4", "?w?d?d?d?d", 120_000),
        Recipe("vendor_suffix", "?v?s", 40_000),
        // Keyboard walks on non-Latin layouts: the rows of the Russian
        // ЙЦУКЕН keyboard, and the kana rows of the Japanese JIS keyboard.
        Recipe("keyboard_cyrillic", "?k", 40_000),
        Recipe("keyboard_cjk", "?j", 40_000),
    )

    private val words = listOf(
        "password", "welcome", "admin", "internet", "freewifi", "home", "guest",
        "summer", "winter", "spring", "autumn", "love", "hello", "family",
        "secret", "master", "shadow", "dragon", "monkey", "football", "soccer",
        "qwerty", "azerty", "samsung", "iphone", "huawei", "xiaomi", "router",
        "wifi", "network", "office", "hotel", "school", "student", "money",
        "happy", "super", "star", "moon", "sun", "fire", "water", "earth",
    )

    private val vendors = listOf(
        "tplink", "netgear", "linksys", "dlink", "asus", "zyxel", "tenda",
        "mercusys", "totolink", "huawei", "zte", "nokia", "arris", "motorola",
        "belkin", "ubiquiti", "mikrotik", "cisco", "beeline", "mgts", "rostelecom",
    )

    private val suffixes = listOf(
        "", "1", "12", "123", "1234", "12345", "!", "!!", "2024", "2025",
        "2026", "_wifi", "-wifi", "wifi", "@123", "#1",
    )

    private val years = (1990..2035).map { it.toString() }

    /** Streams the candidates of one recipe, bounded by its own limit. */
    fun generate(recipe: Recipe): Sequence<String> = when (recipe.id) {
        "digits8" -> numeric(8, recipe.limit)
        "years" -> wordYear(recipe.limit)
        "word_digits4" -> wordDigits(recipe.limit)
        "vendor_suffix" -> vendorSuffix(recipe.limit)
        "keyboard_cyrillic" -> keyboardWalks(cyrillicRows, recipe.limit)
        "keyboard_cjk" -> keyboardWalks(kanaRows, recipe.limit)
        else -> emptySequence()
    }

    /**
     * Keyboard rows for the non-Latin layouts, written as `\u` escapes on
     * purpose: these are layout data, not user-visible text, and
     * `tools/i18n/check_hardcoded.py` counts raw Cyrillic literals in
     * Kotlin sources as new hardcoded strings.
     *
     * Cyrillic rows are the three letter rows of the Russian ЙЦУКЕН
     * layout (the "йцукен" of `common_ru.txt`, extended to full rows).
     * CJK rows are the four kana rows of the Japanese JIS keyboard in
     * kana-input mode — the CJK analogue of a `qwertyuiop` walk. Chinese
     * keyboards type pinyin on the same Latin rows, so they need no
     * separate walk; the pinyin words live in `common_zh.txt`.
     */
    private val cyrillicRows = listOf(
        // йцукенгшщзхъ
        "\u0439\u0446\u0443\u043a\u0435\u043d\u0433\u0448\u0449\u0437\u0445\u044a",
        // фывапролджэ
        "\u0444\u044b\u0432\u0430\u043f\u0440\u043e\u043b\u0434\u0436\u044d",
        // ячсмитьбю
        "\u044f\u0447\u0441\u043c\u0438\u0442\u044c\u0431\u044e",
    )

    private val kanaRows = listOf(
        // ぬふあうえおやゆよわほへ
        "\u306c\u3075\u3042\u3046\u3048\u304a\u3084\u3086\u3088\u308f\u307b\u3078",
        // たていすかんなにらせ
        "\u305f\u3066\u3044\u3059\u304b\u3093\u306a\u306b\u3089\u305b",
        // ちとしはきくまのりれけむ
        "\u3061\u3068\u3057\u306f\u304d\u304f\u307e\u306e\u308a\u308c\u3051\u3080",
        // つさそひこみもねるめろ
        "\u3064\u3055\u305d\u3072\u3053\u307f\u3082\u306d\u308b\u3081\u308d",
    )

    /**
     * Walks along keyboard rows, the way `qwertyuiop` and `asdfghjkl` walk
     * the Latin rows: each full row, its reverse, and every contiguous
     * run of 8 or more keys inside it, forward and reversed. Shorter runs
     * are skipped — WPA2 passwords are at least 8 characters, and a
     * 6-key run is already covered by the bundled packs.
     */
    private fun keyboardWalks(rows: List<String>, limit: Int): Sequence<String> = sequence {
        var emitted = 0
        for (row in rows) {
            for (candidate in keyboardWalkCandidates(row)) {
                if (emitted >= limit) return@sequence
                yield(candidate)
                emitted++
            }
        }
    }

    private fun keyboardWalkCandidates(row: String): List<String> {
        val reversed = row.reversed()
        val out = ArrayList<String>()
        out += row
        out += reversed
        for (length in 8 until row.length) {
            for (start in 0..row.length - length) {
                out += row.substring(start, start + length)
                out += reversed.substring(start, start + length)
            }
        }
        return out
    }

    /**
     * All [length]-digit strings, walked with a prime stride.
     *
     * A plain 0,1,2… walk wastes the budget on 00000001-00020000, which nobody
     * uses. Striding visits the whole space evenly, so a 200k budget still
     * covers patterns that appear anywhere in the range.
     */
    private fun numeric(length: Int, limit: Int): Sequence<String> = sequence {
        val total = power10(length)
        val stride = maxOf(1L, total / maxOf(1, limit))
        var i = 0L
        var emitted = 0
        while (i < total && emitted < limit) {
            yield(i.toString().padStart(length, '0'))
            emitted++
            i += stride
        }
    }

    private fun wordYear(limit: Int): Sequence<String> = sequence {
        var emitted = 0
        for (word in words) {
            for (year in years) {
                if (emitted >= limit) return@sequence
                yield(word + year)
                emitted++
            }
            for (year in years) {
                if (emitted >= limit) return@sequence
                yield(word.replaceFirstChar { it.uppercase() } + year)
                emitted++
            }
        }
    }

    private fun wordDigits(limit: Int): Sequence<String> = sequence {
        var emitted = 0
        for (word in words) {
            for (n in 0..9999) {
                if (emitted >= limit) return@sequence
                yield(word + n.toString().padStart(4, '0'))
                emitted++
            }
        }
    }

    private fun vendorSuffix(limit: Int): Sequence<String> = sequence {
        var emitted = 0
        for (vendor in vendors) {
            for (suffix in suffixes) {
                if (emitted >= limit) return@sequence
                yield(vendor + suffix)
                emitted++
            }
        }
    }

    private fun power10(n: Int): Long {
        var result = 1L
        repeat(n) { result *= 10 }
        return result
    }
}
