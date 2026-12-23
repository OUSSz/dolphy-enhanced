package com.droid.dolphy

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Tests for [FunctionsFavourites], the pure list logic behind the Functions
 * screen favourites and recent sections. Persistence (SharedPreferences
 * read/write in [SpamViewModel]) is not covered here — it needs a real
 * Context — only the list transformations the ViewModel delegates to.
 */
class FunctionsFavouritesTest {

    // ------------------------------------------------------------------
    // toggleFavourite
    // ------------------------------------------------------------------

    @Test
    fun `toggleFavourite adds a route that is not a favourite`() {
        assertEquals(
            listOf("ble_spam_screen"),
            FunctionsFavourites.toggleFavourite(emptyList(), "ble_spam_screen")
        )
    }

    @Test
    fun `toggleFavourite appends in starring order`() {
        val favourites = listOf("ble_spam_screen")
        assertEquals(
            listOf("ble_spam_screen", "other/nfc_tools"),
            FunctionsFavourites.toggleFavourite(favourites, "other/nfc_tools")
        )
    }

    @Test
    fun `toggleFavourite removes a route that is already a favourite`() {
        val favourites = listOf("ble_spam_screen", "other/nfc_tools")
        assertEquals(
            listOf("other/nfc_tools"),
            FunctionsFavourites.toggleFavourite(favourites, "ble_spam_screen")
        )
    }

    @Test
    fun `toggleFavourite twice returns to the original list`() {
        val favourites = listOf("ble_spam_screen")
        val toggled = FunctionsFavourites.toggleFavourite(favourites, "other/nfc_tools")
        assertEquals(favourites, FunctionsFavourites.toggleFavourite(toggled, "other/nfc_tools"))
    }

    // ------------------------------------------------------------------
    // addRecent
    // ------------------------------------------------------------------

    @Test
    fun `addRecent puts a new route first`() {
        assertEquals(
            listOf("other/nfc_tools", "ble_spam_screen"),
            FunctionsFavourites.addRecent(listOf("ble_spam_screen"), "other/nfc_tools")
        )
    }

    @Test
    fun `addRecent moves a reused route to the front without duplicating it`() {
        val recent = listOf("ble_spam_screen", "other/nfc_tools", "other/qr_tools")
        assertEquals(
            listOf("other/nfc_tools", "ble_spam_screen", "other/qr_tools"),
            FunctionsFavourites.addRecent(recent, "other/nfc_tools")
        )
    }

    @Test
    fun `addRecent reusing the most recent route is a no-op`() {
        val recent = listOf("ble_spam_screen", "other/nfc_tools")
        assertEquals(recent, FunctionsFavourites.addRecent(recent, "ble_spam_screen"))
    }

    @Test
    fun `addRecent caps the list at MAX_RECENT and drops the oldest`() {
        val recent = (1..FunctionsFavourites.MAX_RECENT).map { "route_$it" }
        val updated = FunctionsFavourites.addRecent(recent, "route_new")
        assertEquals(FunctionsFavourites.MAX_RECENT, updated.size)
        assertEquals("route_new", updated.first())
        assertEquals("route_${FunctionsFavourites.MAX_RECENT - 1}", updated.last())
        assertEquals(false, updated.contains("route_${FunctionsFavourites.MAX_RECENT}"))
    }

    @Test
    fun `addRecent honours a custom cap`() {
        val recent = listOf("route_1", "route_2", "route_3")
        assertEquals(
            listOf("route_new", "route_1"),
            FunctionsFavourites.addRecent(recent, "route_new", maxSize = 2)
        )
    }

    // ------------------------------------------------------------------
    // parse / serialise round-trip
    // ------------------------------------------------------------------

    @Test
    fun `parseStoredRoutes splits on commas and drops blanks`() {
        assertEquals(
            listOf("ble_spam_screen", "other/nfc_tools"),
            FunctionsFavourites.parseStoredRoutes("ble_spam_screen,other/nfc_tools,")
        )
        assertEquals(emptyList<String>(), FunctionsFavourites.parseStoredRoutes(""))
        assertEquals(emptyList<String>(), FunctionsFavourites.parseStoredRoutes(null))
        assertEquals(
            listOf("ble_spam_screen"),
            FunctionsFavourites.parseStoredRoutes("  ble_spam_screen , ,")
        )
    }

    @Test
    fun `serialise and parse round-trip`() {
        val routes = listOf("ble_spam_screen", "other/nfc_tools", "plugin/abc/screen_1")
        assertEquals(
            routes,
            FunctionsFavourites.parseStoredRoutes(FunctionsFavourites.serialiseRoutes(routes))
        )
        assertEquals("", FunctionsFavourites.serialiseRoutes(emptyList()))
    }
}
