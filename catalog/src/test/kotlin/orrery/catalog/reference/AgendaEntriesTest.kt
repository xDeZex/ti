package orrery.catalog.reference

import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test
import orrery.catalog.Catalog

class AgendaEntriesTest {
    private val catalog = Catalog.load()
    private val entries = catalog.agendaEntries()
    private val index = ReferenceIndex(entries)

    @Test
    fun `the two printings of Representative Government differ`() {
        val found = index.search("representative government")
        assertEquals(2, found.size)
        assertEquals(listOf(false, true), found.map { it.older })
    }

    @Test
    fun `agendas are found by what they elect and by removal`() {
        assertTrue(index.search("elect hazardous planet").any { it.title == "Core Mining" })
        assertTrue(index.search("removed prophecy of kings").any { it.title == "Senate Sanctuary" })
    }
}
