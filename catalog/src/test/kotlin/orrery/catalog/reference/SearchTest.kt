package orrery.catalog.reference

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import orrery.catalog.Box
import orrery.catalog.Catalog

class SearchTest {
    private val index = ReferenceIndex(Catalog.load().referenceEntries())

    private fun titles(query: String, box: Box? = null) = index.search(query, box = box).map { it.title }

    @Test
    fun `a title is found from its first letters, whatever the case`() {
        assertEquals("Trade", titles("TRA").first())
    }

    @Test
    fun `text inside a card is found after the titles`() {
        assertTrue("Leadership" in titles("command tokens"))
    }

    @Test
    fun `every word has to match`() {
        assertEquals(emptyList(), titles("trade zzz"))
    }

    @Test
    fun `punctuation is not needed`() {
        val entry = Entry(EntryKind.StrategyCard, "x", "X-89 Weapon", "", Box.Base, emptyList())
        listOf("x-89", "x89", "x 89", "89 weapon").forEach {
            assertEquals(
                listOf("X-89 Weapon"),
                ReferenceIndex(listOf(entry)).search(it).map { found ->
                    found.title
                },
                it,
            )
        }
    }

    @Test
    fun `the unsearched list begins with the strategy cards in initiative order`() {
        assertEquals(listOf("Leadership", "Diplomacy", "Politics"), titles("").distinct().take(3))
    }

    @Test
    fun `the box narrows the result`() {
        val found = index.search("", EntryKind.StrategyCard, Box.ThundersEdge).map { it.title }
        assertEquals(listOf("Construction", "Warfare"), found)
    }
}
