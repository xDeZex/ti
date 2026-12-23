package orrery.catalog.reference

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import orrery.catalog.Catalog

class PlanetEntriesTest {
    private val catalog = Catalog.load()
    private val entries = catalog.planetEntries()
    private val index = ReferenceIndex(entries)

    private fun lines(entry: Entry) = entry.details.flatMap { it.lines }

    @Test
    fun `mecatol finds Mecatol Rex first, the base printing marked older`() {
        val found = index.search("mecatol").take(2)
        assertEquals(listOf("Mecatol Rex", "Mecatol Rex"), found.map { it.title })
        assertEquals(listOf(false, true), found.map { it.older })
        assertTrue("earlier printing" in found.last().subtitle)
    }

    @Test
    fun `a home planet names its faction and tile`() {
        val jord = index.search("jord").first()
        assertTrue("The Federation of Sol" in lines(jord))
        assertTrue("Tile 01." in lines(jord))
    }

    @Test
    fun `a legendary ability is searchable`() {
        assertEquals("Primor", index.search("atrament").first().title)
    }
}
