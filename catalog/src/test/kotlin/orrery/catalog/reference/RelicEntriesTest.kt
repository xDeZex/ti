package orrery.catalog.reference

import kotlin.test.assertEquals
import kotlin.test.assertFalse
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

    @Test
    fun `every record has an entry`() {
        assertEquals(catalog.relics.map { it.id.value }.toSet(), entries.map { it.id }.toSet())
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
