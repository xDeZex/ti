package orrery.catalog.reference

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
}
