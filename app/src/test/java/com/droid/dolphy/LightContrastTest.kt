package com.droid.dolphy

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Item 20 — light-theme contrast pass. The WCAG AA bar is 4.5:1 for normal
 * text (3:1 for large text and UI components); the helpers target 4.5:1
 * against white, the lightest surface, so every light surface passes.
 */
class LightContrastTest {

    private val white = Color.White

    @Test
    fun `contrastRatio is 21 for black on white and 1 for identical colours`() {
        assertEquals(21f, contrastRatio(Color.Black, white), 0.01f)
        assertEquals(1f, contrastRatio(white, white), 0.001f)
    }

    @Test
    fun `darkenToContrast reaches AA for every built-in preset accent`() {
        val accents = ThemePresets.BUILT_IN
            .flatMap { listOf(it.globalAccentArgb) + it.sectionAccents.values }
            .map { Color(it) }
        assertTrue(accents.isNotEmpty())
        for (accent in accents) {
            val fixed = darkenToContrast(accent, white)
            assertTrue(
                "accent $accent darkened to $fixed is below 4.5:1 " +
                    "(${contrastRatio(fixed, white)})",
                contrastRatio(fixed, white) >= 4.5f,
            )
        }
    }

    @Test
    fun `darkenToContrast reaches AA for every hardcoded status colour used as text`() {
        val failing = listOf(
            Color(0xFF4CAF50), // status green (NRF chips, LAN buttons, HID, chat badge)
            Color(0xFF2196F3), // status blue (NRF chips, LAN buttons)
            Color(0xFFFF9800), // status orange (NRF chips, LAN buttons)
            Color(0xFFF44336), // status red (LAN buttons, SignalRow)
            Color(0xFFFF5252), // bright red (RGB picker, QR delete)
            Color(0xFF69F0AE), // bright green (RGB picker)
            Color(0xFF448AFF), // bright blue (RGB picker)
            Color(0xFF00FF00), // pure green (network hub success)
            Color(0xFFFF6D00), // deep orange (SignalRow)
            Color(0xFF607D8B), // blue grey (LAN device icon)
            Color(0xFF9E9E9E), // grey (LAN device icon)
            Color(0xFFFF6600), // default orange accent
            Color(0xFF18FFFF), // bright cyan accent
            Color(0xFFE040FB), // bright purple accent
        )
        for (color in failing) {
            val fixed = darkenToContrast(color, white)
            assertTrue(
                "colour $color darkened to $fixed is below 4.5:1 " +
                    "(${contrastRatio(fixed, white)})",
                contrastRatio(fixed, white) >= 4.5f,
            )
            // White text on the darkened colour also passes, so the same
            // colour stays usable as a button/badge background.
            assertTrue(contrastRatio(white, fixed) >= 4.5f)
        }
    }

    @Test
    fun `darkenToContrast leaves already-passing colours unchanged`() {
        val passing = listOf(
            Color(0xFF9C27B0),
            Color(0xFF1565C0),
            Color(0xFF2E7D32),
            Color.Black,
        )
        for (color in passing) {
            assertEquals(color, darkenToContrast(color, white))
        }
    }

    @Test
    fun `darkenToContrast never makes contrast worse`() {
        val colours = listOf(
            Color(0xFFFF6600),
            Color(0xFF69F0AE),
            Color(0xFF00FF00),
            Color(0xFF9E9E9E),
        )
        for (color in colours) {
            val fixed = darkenToContrast(color, white)
            assertTrue(contrastRatio(fixed, white) >= contrastRatio(color, white))
        }
    }
}
