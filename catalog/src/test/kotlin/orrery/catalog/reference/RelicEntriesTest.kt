package orrery.catalog.reference

import kotlin.test.assertTrue
import org.junit.Test
import orrery.catalog.Catalog

class RelicEntriesTest {
    private val catalog = Catalog.load()
    private val entries = catalog.relicEntries()
    private val index = ReferenceIndex(entries)

    private fun Entry.lines() = details.flatMap { it.lines }

    @Test
    fun `a relic is found by name with its scoring`() {
        val shard = index.search("shard of the throne").single()
        assertTrue("The point can be lost again" in shard.lines())
    }

    @Test
    fun `a relic is found by what it does`() {
        assertTrue(index.search("die roll").any { it.title == "Heart of Ixth" })
    }
}
