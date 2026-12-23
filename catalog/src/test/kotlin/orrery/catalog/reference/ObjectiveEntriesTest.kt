package orrery.catalog.reference

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import orrery.catalog.Catalog

class ObjectiveEntriesTest {
    private val catalog = Catalog.load()
    private val entries = catalog.objectiveEntries()
    private val index = ReferenceIndex(entries)

    private fun lines(entry: Entry) = entry.details.flatMap { it.lines }

    @Test
    fun `every objective has one entry`() {
        assertEquals(catalog.objectives.size, entries.size)
    }

    @Test
    fun `an objective is found by name with its stage and points`() {
        val found = index.search("corner the mar").first()
        assertEquals("Stage I public objective · 1 point", found.subtitle)
        assertTrue("Scored in the status phase." in lines(found))
    }

    @Test
    fun `an objective is found by its condition`() {
        assertTrue(index.search("5 dreadnoughts").any { it.title == "Gather a Mighty Fleet" })
    }

    @Test
    fun `title and subtitle tell entries apart`() {
        assertEquals(entries.size, entries.distinctBy { it.title to it.subtitle }.size)
    }

    @Test
    fun `no entry shows a raw id or null`() {
        val ids = catalog.objectives.map { it.id.value }.toSet()
        entries.flatMap { lines(it) + it.title + it.subtitle }.forEach {
            assertFalse(it in ids || "_" in it || "null" in it || "see notes" in it, it)
        }
    }
}
