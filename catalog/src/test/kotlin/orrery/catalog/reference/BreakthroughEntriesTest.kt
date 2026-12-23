package orrery.catalog.reference

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test
import orrery.catalog.Catalog

class BreakthroughEntriesTest {
    private val catalog = Catalog.load()
    private val entries = catalog.breakthroughEntries()
    private val index = ReferenceIndex(entries)

    private fun Entry.lines() = details.flatMap { it.lines }

    @Test
    fun `a breakthrough is found by faction with its synergy`() {
        val found = index.search("barony letnev").single()
        assertEquals("Gravleash Maneuvers", found.title)
        assertTrue("Links blue (propulsion) and red (warfare) technology" in found.lines())
    }

    @Test
    fun `the Keleres card names all three variants`() {
        val card = index.search("keleres").single()
        assertEquals("Breakthrough, The Council Keleres", card.subtitle)
        assertTrue("The Council Keleres - Xxcha" in card.lines())
    }

    @Test
    fun `a flipping card names its other side`() {
        assertTrue("Flips to The Reaping" in index.search("the sowing").first().lines())
    }

    @Test
    fun `every record has an entry`() {
        assertEquals(catalog.breakthroughs.map { it.id.value }.toSet(), entries.map { it.id }.toSet())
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
