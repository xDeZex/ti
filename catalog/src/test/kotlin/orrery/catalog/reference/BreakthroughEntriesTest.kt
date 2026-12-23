package orrery.catalog.reference

import kotlin.test.assertEquals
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
}
