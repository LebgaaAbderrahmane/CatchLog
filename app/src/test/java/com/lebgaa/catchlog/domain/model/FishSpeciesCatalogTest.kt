package com.lebgaa.catchlog.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FishSpeciesCatalogTest {

    @Test
    fun allContainsUniqueNamedSpecies() {
        val all = FishSpeciesCatalog.all
        assertEquals(28, all.size)
        assertEquals(all.size, all.map { it.name }.toSet().size)
        assertEquals(all.size, all.map { it.frenchName }.toSet().size)
        assertTrue(all.all { it.name.isNotBlank() && it.frenchName.isNotBlank() })
    }

    @Test
    fun findByNameMatchesTrimmedEnglishAndFrenchNamesIgnoringCase() {
        assertEquals("Mackerel", FishSpeciesCatalog.findByName("  maquereau ")?.name)
        assertEquals("Tuna", FishSpeciesCatalog.findByName("THON")?.name)
        assertEquals("Gilt-head Bream", FishSpeciesCatalog.findByName("dorade ROYALE")?.name)
        assertNull(FishSpeciesCatalog.findByName(""))
        assertNull(FishSpeciesCatalog.findByName("   "))
        assertNull(FishSpeciesCatalog.findByName("Unknown Fish"))
    }

    @Test
    fun filterByNamesCanonicalizesDeduplicatesAndKeepsCatalogOrder() {
        val filtered = FishSpeciesCatalog.filterByNames(
            listOf(
                "sardine",
                " MACKEREL ",
                "Maquereau",
                "Thon",
                "Unknown Fish",
                "  ",
            ),
        )
        assertEquals(listOf("Mackerel", "Sardine", "Tuna"), filtered.map { it.name })
    }

    @Test
    fun filterByNamesReturnsEmptyWhenNoCatchMatchesCatalog() {
        assertTrue(FishSpeciesCatalog.filterByNames(emptyList()).isEmpty())
        assertTrue(FishSpeciesCatalog.filterByNames(listOf("Unknown Fish", "🐟")).isEmpty())
    }
}
