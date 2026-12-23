package orrery.catalog.reference

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test
import orrery.catalog.Catalog

class AgendaEntriesTest {
    private val catalog = Catalog.load()
    private val entries = catalog.agendaEntries()
    private val index = ReferenceIndex(entries)

    private fun Entry.lines() = details.flatMap { it.lines }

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

    @Test
    fun `every record has an entry`() {
        assertEquals(catalog.agendas.map { it.id.value }.toSet(), entries.map { it.id }.toSet())
    }

    @Test
    fun `title and subtitle tell entries apart`() {
        assertEquals(entries.size, entries.map { it.title to it.subtitle }.toSet().size)
    }

    @Test
    fun `no entry shows a raw id or null`() {
        val raw = Regex("\\bnull\\b|[a-z]_[a-z]")
        entries.forEach { entry ->
            (entry.lines() + entry.title + entry.subtitle).forEach {
                assertFalse(raw.containsMatchIn(it), "${entry.id}: $it")
            }
        }
    }
}
