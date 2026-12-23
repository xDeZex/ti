package orrery.catalog

import kotlin.test.Test
import kotlin.test.assertEquals

class CatalogTest {
    private val catalog = Catalog.load()

    @Test
    fun `the current strategy cards are one per initiative`() {
        val current = catalog.strategyCards.filter { it.current }
        assertEquals((1..8).toList(), current.map { it.initiative }.sorted())
    }

    @Test
    fun `strategy card ids are unique`() {
        val ids = catalog.strategyCards.map { it.id }
        assertEquals(ids.distinct(), ids)
    }
}
