package orrery.catalog

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ExpeditionSliceTest {
    private val catalog = Catalog.load()

    private fun slices(thundersEdge: Boolean) =
        Ruleset(RulesetConfig(pok = true, thundersEdge, 10, emptySet()), catalog).expeditionSlices()

    @Test
    fun `the expedition has six slices, each with its own cost`() {
        assertEquals(6, slices(thundersEdge = true).map { it.cost }.toSet().size)
        assertTrue(slices(thundersEdge = true).none { it.name.isBlank() || it.cost.isBlank() })
    }

    @Test
    fun `there is no expedition without its box`() {
        assertEquals(emptyList(), slices(thundersEdge = false))
    }
}
