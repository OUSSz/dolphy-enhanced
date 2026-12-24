package com.droid.dolphy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IrRemoteSearchTest {

    private val fakeIndex = mapOf(
        "tvs/Samsung" to mapOf("UE55AU7100" to "tvs/Samsung/UE55AU7100.ir", "QN90B" to "tvs/Samsung/QN90B.ir"),
        "tvs/LG" to mapOf("OLED55C2" to "tvs/LG/OLED55C2.ir"),
        "acs/Daikin" to mapOf("FTXM35" to "acs/Daikin/FTXM35.ir"),
        "speakers/Samsung" to mapOf("HW-Q600B" to "speakers/Samsung/HW-Q600B.ir")
    )

    @Test
    fun `query matching a brand returns that brand's models`() {
        val results = searchFlipperIndex(fakeIndex, "samsung", limit = 40)
        assertEquals(listOf("HW-Q600B", "QN90B", "UE55AU7100"), results.map { it.model }.sorted())
        assertTrue(results.all { it.brand == "Samsung" })
    }

    @Test
    fun `query matching only a model number still finds it`() {
        val results = searchFlipperIndex(fakeIndex, "ue55au7100", limit = 40)
        assertEquals(listOf("UE55AU7100"), results.map { it.model })
        assertEquals("Samsung", results.single().brand)
        assertEquals("tvs", results.single().category)
    }

    @Test
    fun `query is case-insensitive`() {
        val results = searchFlipperIndex(fakeIndex, "SaMsUnG", limit = 40)
        assertEquals(3, results.size)
    }

    @Test
    fun `category filter narrows results to one device type`() {
        val results = searchFlipperIndex(fakeIndex, "samsung", limit = 40, category = "tvs")
        assertEquals(listOf("QN90B", "UE55AU7100"), results.map { it.model }.sorted())
        assertTrue(results.all { it.category == "tvs" })
    }

    @Test
    fun `brand filter narrows results to one brand`() {
        val results = searchFlipperIndex(fakeIndex, "samsung", limit = 40, brand = "Samsung")
        assertEquals(3, results.size)
        val tvOnly = searchFlipperIndex(fakeIndex, "samsung", limit = 40, category = "tvs", brand = "Samsung")
        assertEquals(listOf("QN90B", "UE55AU7100"), tvOnly.map { it.model }.sorted())
    }

    @Test
    fun `category filter excludes other device types even when the brand matches`() {
        val results = searchFlipperIndex(fakeIndex, "samsung", limit = 40, category = "acs")
        assertTrue(results.isEmpty())
    }

    @Test
    fun `blank query with a filter returns the filtered catalogue`() {
        val results = searchFlipperIndex(fakeIndex, "", limit = 40, category = "acs")
        assertEquals(listOf("FTXM35"), results.map { it.model })
        val all = searchFlipperIndex(fakeIndex, "", limit = 40)
        assertEquals(5, all.size)
    }

    @Test
    fun `limit is respected`() {
        val results = searchFlipperIndex(fakeIndex, "", limit = 2)
        assertEquals(2, results.size)
    }

    @Test
    fun `unmatched query returns nothing`() {
        assertTrue(searchFlipperIndex(fakeIndex, "zzzzqqq", limit = 40).isEmpty())
    }

    @Test
    fun `recent list puts a reopened remote first and caps at ten`() {
        val first = IrRecentRemote("M1", "Samsung", "r1")
        val second = IrRecentRemote("M2", "LG", "r2")
        var list = updateRecentList(emptyList(), first)
        list = updateRecentList(list, second)
        assertEquals(listOf("M2", "M1"), list.map { it.title })
        list = updateRecentList(list, first)
        assertEquals(listOf("M1", "M2"), list.map { it.title })

        var long = emptyList<IrRecentRemote>()
        for (i in 0 until 12) {
            long = updateRecentList(long, IrRecentRemote("M$i", "B", "r$i"))
        }
        assertEquals(IrRecentStore.MAX_RECENT, long.size)
        assertEquals("M11", long.first().title)
    }

    @Test
    fun `recent list ignores entries without title or route`() {
        val list = updateRecentList(emptyList(), IrRecentRemote("", "B", "r1"))
        assertTrue(list.isEmpty())
        val list2 = updateRecentList(emptyList(), IrRecentRemote("M1", "B", ""))
        assertTrue(list2.isEmpty())
    }
}
