package com.droid.dolphy.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WordlistGeneratorTest {

    @Test
    fun `numeric recipe stops at its limit and keeps every candidate distinct`() {
        val recipe = WordlistGenerator.Recipe("digits8", "?d?d?d?d?d?d?d?d", limit = 1_000)
        val candidates = WordlistGenerator.generate(recipe).toList()

        assertEquals(1_000, candidates.size)
        assertEquals(1_000, candidates.toSet().size)
        assertTrue(candidates.all { candidate -> candidate.length == 8 && candidate.all { it.isDigit() } })
    }

    @Test
    fun `word plus year starts with the first word and the first year`() {
        val recipe = WordlistGenerator.Recipe("years", "?w?Y", limit = 4)
        assertEquals(
            listOf("password1990", "password1991", "password1992", "password1993"),
            WordlistGenerator.generate(recipe).toList(),
        )
    }

    @Test
    fun `generation is bounded by the recipe limit`() {
        WordlistGenerator.recipes.forEach { recipe ->
            val small = recipe.copy(limit = 50)
            assertEquals(50, WordlistGenerator.generate(small).count())
        }
    }

    @Test
    fun `unknown recipe emits nothing`() {
        val unknown = WordlistGenerator.Recipe("does-not-exist", "?d")
        assertEquals(0, WordlistGenerator.generate(unknown).count())
    }

    // ------------------------------------------------------------------
    // Recipe catalogue
    // ------------------------------------------------------------------

    @Test
    fun `the shipped recipes are the six documented ones in order`() {
        assertEquals(
            listOf("digits8", "years", "word_digits4", "vendor_suffix", "keyboard_cyrillic", "keyboard_cjk"),
            WordlistGenerator.recipes.map { it.id },
        )
        assertEquals(listOf(200_000, 60_000, 120_000, 40_000, 40_000, 40_000), WordlistGenerator.recipes.map { it.limit })
    }

    @Test
    fun `the recipe limits add up to the generated pack size`() {
        assertEquals(500_000, WordlistGenerator.recipes.sumOf { it.limit })
    }

    @Test
    fun `a recipe defaults to a 250k limit and no suffix`() {
        val recipe = WordlistGenerator.Recipe("digits8", "?d?d?d?d?d?d?d?d")
        assertEquals(250_000, recipe.limit)
        assertEquals("", recipe.suffix)
    }

    // ------------------------------------------------------------------
    // digits8: strided numeric walk
    // ------------------------------------------------------------------

    @Test
    fun `digits8 walks the space with a stride instead of counting from zero`() {
        val candidates = WordlistGenerator.generate(
            WordlistGenerator.Recipe("digits8", "?d?d?d?d?d?d?d?d", limit = 10)
        ).toList()
        assertEquals(
            listOf(
                "00000000", "10000000", "20000000", "30000000", "40000000",
                "50000000", "60000000", "70000000", "80000000", "90000000",
            ),
            candidates,
        )
    }

    @Test
    fun `digits8 candidates are sorted ascending and zero padded`() {
        val candidates = WordlistGenerator.generate(
            WordlistGenerator.Recipe("digits8", "?d?d?d?d?d?d?d?d", limit = 1_000)
        ).toList()
        assertEquals("00000000", candidates.first())
        assertEquals("00100000", candidates[1])
        assertEquals("99900000", candidates.last())
        assertEquals(candidates.sorted(), candidates)
    }

    @Test
    fun `digits8 with the shipped limit emits 200k distinct 8-digit strings`() {
        val recipe = WordlistGenerator.recipes.first { it.id == "digits8" }
        val candidates = WordlistGenerator.generate(recipe).toList()
        assertEquals(200_000, candidates.size)
        assertEquals(200_000, candidates.toSet().size)
        assertEquals(listOf("00000000", "00000500", "00001000"), candidates.take(3))
    }

    // ------------------------------------------------------------------
    // years: word + year, lowercase then capitalised
    // ------------------------------------------------------------------

    @Test
    fun `word plus year covers every year before capitalising the word`() {
        val candidates = WordlistGenerator.generate(
            WordlistGenerator.Recipe("years", "?w?Y", limit = 100)
        ).toList()
        assertEquals(100, candidates.size)
        assertEquals("password1990", candidates.first())
        assertEquals("password2035", candidates[45])
        assertEquals("Password1990", candidates[46])
        assertEquals("Password2035", candidates[91])
        assertEquals("welcome1997", candidates.last())
    }

    @Test
    fun `word plus year exhausts its space below the recipe limit`() {
        // 43 words x 46 years (1990..2035) x 2 casings = 3956 candidates.
        val recipe = WordlistGenerator.recipes.first { it.id == "years" }
        val candidates = WordlistGenerator.generate(recipe).toList()
        assertEquals(3_956, candidates.size)
        assertEquals(3_956, candidates.toSet().size)
        assertEquals("Earth2035", candidates.last())
    }

    // ------------------------------------------------------------------
    // word_digits4: word + 4 digits
    // ------------------------------------------------------------------

    @Test
    fun `word plus digits pads the number to four digits`() {
        val candidates = WordlistGenerator.generate(
            WordlistGenerator.Recipe("word_digits4", "?w?d?d?d?d", limit = 3)
        ).toList()
        assertEquals(listOf("password0000", "password0001", "password0002"), candidates)
    }

    @Test
    fun `word plus digits moves to the next word after 10000 numbers`() {
        val candidates = WordlistGenerator.generate(
            WordlistGenerator.Recipe("word_digits4", "?w?d?d?d?d", limit = 10_001)
        ).toList()
        assertEquals(10_001, candidates.size)
        assertEquals("password9999", candidates[9_999])
        assertEquals("welcome0000", candidates.last())
        assertEquals(10_001, candidates.toSet().size)
    }

    // ------------------------------------------------------------------
    // vendor_suffix: vendor + suffix
    // ------------------------------------------------------------------

    @Test
    fun `vendor suffix starts with the bare vendor name then its suffixes`() {
        val candidates = WordlistGenerator.generate(
            WordlistGenerator.Recipe("vendor_suffix", "?v?s", limit = 5)
        ).toList()
        assertEquals(listOf("tplink", "tplink1", "tplink12", "tplink123", "tplink1234"), candidates)
    }

    @Test
    fun `vendor suffix exhausts its space below the recipe limit`() {
        // 21 vendors x 16 suffixes = 336 candidates.
        val recipe = WordlistGenerator.recipes.first { it.id == "vendor_suffix" }
        val candidates = WordlistGenerator.generate(recipe).toList()
        assertEquals(336, candidates.size)
        assertEquals(336, candidates.toSet().size)
        assertEquals("netgear", candidates[16])
        assertEquals("rostelecom#1", candidates.last())
    }

    // ------------------------------------------------------------------
    // keyboard_cyrillic / keyboard_cjk: non-Latin keyboard walks
    // ------------------------------------------------------------------

    @Test
    fun `cyrillic keyboard walks start with the full top row then its reverse`() {
        val candidates = WordlistGenerator.generate(
            WordlistGenerator.Recipe("keyboard_cyrillic", "?k")
        ).toList()
        assertEquals(56, candidates.size)
        assertEquals(56, candidates.toSet().size)
        assertEquals(
            // йцукенгшщзхъ
            "\u0439\u0446\u0443\u043a\u0435\u043d\u0433\u0448\u0449\u0437\u0445\u044a",
            candidates.first(),
        )
        assertEquals(
            // ъхзщшгнекуцй
            "\u044a\u0445\u0437\u0449\u0448\u0433\u043d\u0435\u043a\u0443\u0446\u0439",
            candidates[1],
        )
        assertTrue(candidates.all { it.length >= 8 && it.all { ch -> ch in '\u0400'..'\u04FF' } })
    }

    @Test
    fun `cjk keyboard walks start with the full first kana row then its reverse`() {
        val candidates = WordlistGenerator.generate(
            WordlistGenerator.Recipe("keyboard_cjk", "?j")
        ).toList()
        assertEquals(92, candidates.size)
        assertEquals(92, candidates.toSet().size)
        assertEquals(
            // ぬふあうえおやゆよわほへ
            "\u306c\u3075\u3042\u3046\u3048\u304a\u3084\u3086\u3088\u308f\u307b\u3078",
            candidates.first(),
        )
        assertEquals(
            // へほわよゆやおえうあふぬ
            "\u3078\u307b\u308f\u3088\u3086\u3084\u304a\u3048\u3046\u3042\u3075\u306c",
            candidates[1],
        )
        assertTrue(candidates.all { it.length >= 8 && it.all { ch -> ch in '\u3040'..'\u309F' } })
    }

    @Test
    fun `keyboard recipes exhaust their space below the recipe limit`() {
        // Cyrillic rows of 12, 11 and 9 keys: 30 + 20 + 6 candidates.
        // Kana rows of 12, 10, 12 and 11 keys: 30 + 12 + 30 + 20 candidates.
        assertEquals(
            56,
            WordlistGenerator.generate(
                WordlistGenerator.recipes.first { it.id == "keyboard_cyrillic" }
            ).count(),
        )
        assertEquals(
            92,
            WordlistGenerator.generate(
                WordlistGenerator.recipes.first { it.id == "keyboard_cjk" }
            ).count(),
        )
    }

    // ------------------------------------------------------------------
    // Limits and unknown ids
    // ------------------------------------------------------------------

    @Test
    fun `a zero limit emits nothing for every recipe`() {
        WordlistGenerator.recipes.forEach { recipe ->
            assertEquals(0, WordlistGenerator.generate(recipe.copy(limit = 0)).count())
        }
    }

    @Test
    fun `a negative limit emits nothing for every recipe`() {
        WordlistGenerator.recipes.forEach { recipe ->
            assertEquals(0, WordlistGenerator.generate(recipe.copy(limit = -5)).count())
        }
    }

    @Test
    fun `recipe ids are case sensitive`() {
        assertEquals(0, WordlistGenerator.generate(WordlistGenerator.Recipe("Digits8", "?d")).count())
        assertEquals(0, WordlistGenerator.generate(WordlistGenerator.Recipe("", "?d")).count())
    }

    @Test
    fun `generation is lazy and does not enumerate a huge limit up front`() {
        val huge = WordlistGenerator.Recipe("digits8", "?d?d?d?d?d?d?d?d", limit = Int.MAX_VALUE)
        assertEquals(
            listOf("00000000", "00000001", "00000002"),
            WordlistGenerator.generate(huge).take(3).toList(),
        )
    }
}
