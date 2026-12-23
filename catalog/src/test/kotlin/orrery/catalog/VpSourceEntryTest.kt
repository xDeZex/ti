package orrery.catalog

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class VpSourceEntryTest {
    private val sources = Catalog.load().vpSources
    private val byId = sources.associateBy { it.id.value }

    @Test
    fun `point source ids are unique`() {
        val ids = sources.map { it.id }
        assertEquals(ids.distinct(), ids)
    }

    @Test
    fun `the custodians token is one point that stays`() {
        val custodians = byId.getValue("custodians")
        assertEquals(VpValue.Fixed(1), custodians.vp)
        assertEquals(false, custodians.losable)
    }

    @Test
    fun `Support for the Throne can be lost`() {
        assertTrue(byId.getValue("sftt").losable)
    }

    @Test
    fun `a value that depends on the game is given in words`() {
        listOf("public_objective", "mutiny", "ge_monuments").forEach {
            assertIs<VpValue.Varies>(byId.getValue(it).vp, it)
        }
    }

    @Test
    fun `a fixed value is never negative or above one point`() {
        sources.map { it.vp }.filterIsInstance<VpValue.Fixed>().forEach { assertTrue(it.points in 0..1) }
    }

    @Test
    fun `every galactic event source comes with Thunder's Edge`() {
        val events = sources.filter { it.category == VpSourceEntry.Category.GalacticEvent }
        assertTrue(events.isNotEmpty())
        assertTrue(events.all { it.box == Box.ThundersEdge })
    }
}
