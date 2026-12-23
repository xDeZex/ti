package orrery.catalog.reference

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test
import orrery.catalog.Catalog

class GalacticEventEntriesTest {
    private val catalog = Catalog.load()
    private val entries = catalog.galacticEventEntries()
    private val index = ReferenceIndex(entries)

    private fun Entry.lines() = details.flatMap { it.lines }

    @Test
    fun `an event is found with its rule changes`() {
        val found = index.search("civilized society").single()
        assertTrue("Most victory points wins" in found.lines())
    }

    @Test
    fun `an event is found by what it says about the boxes`() {
        assertTrue(
            index
                .search("cultural exchange")
                .single()
                .lines()
                .contains("Not used"),
        )
    }

    @Test
    fun `every record has an entry`() {
        assertEquals(catalog.galacticEvents.map { it.id.value }.toSet(), entries.map { it.id }.toSet())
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
