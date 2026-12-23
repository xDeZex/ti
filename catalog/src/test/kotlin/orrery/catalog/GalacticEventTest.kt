package orrery.catalog

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GalacticEventTest {
    private val catalog = Catalog.load()
    private val events = catalog.galacticEvents
    private val byId = events.associateBy { it.id.value }

    @Test
    fun `there are twenty events with unique ids`() {
        assertEquals(20, events.size)
        assertEquals(events.size, events.map { it.id }.distinct().size)
    }

    @Test
    fun `complexity is one to three`() {
        assertTrue(events.all { it.complexity in 1..3 })
    }

    @Test
    fun `exactly the limit and end changers carry an effect`() {
        assertTrue(events.all { (it.effect != null) == (it.changesLimits || it.changesGameEnd) })
        assertEquals(
            listOf("age_commerce", "civilized_society"),
            events.filter { it.effect != null }.map { it.id.value },
        )
    }

    @Test
    fun `Civilized Society lifts the public limit and ends after the status phase`() {
        val effect = byId.getValue("civilized_society").effect
        assertEquals(GalacticEvent.PublicsPerStatusPhase.Unlimited, effect?.publicsPerStatusPhase)
        assertEquals(GalacticEvent.GameEnds.EndOfStatusPhaseWithTargetReached, effect?.gameEnds)
        assertNull(effect?.commodityLimit)
    }

    @Test
    fun `Age of Commerce removes the commodity limit`() {
        val effect = byId.getValue("age_commerce").effect
        assertEquals(GalacticEvent.CommodityLimit.Unlimited, effect?.commodityLimit)
        assertNull(effect?.gameEnds)
    }

    @Test
    fun `the events that score points name their source`() {
        val sources = catalog.vpSources.map { it.id }.toSet()
        val named = events.mapNotNull { it.vpSourceId }
        assertEquals(4, named.size)
        assertTrue(named.all { it in sources })
    }

    @Test
    fun `summaries are one short line`() {
        assertTrue(events.all { it.summary.isNotBlank() && it.summary.length <= 200 && '\n' !in it.summary })
    }
}
