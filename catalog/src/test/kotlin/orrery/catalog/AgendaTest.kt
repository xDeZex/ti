package orrery.catalog

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AgendaTest {
    private val agendas = Catalog.load().agendas
    private val byId = agendas.associateBy { it.id.value }

    @Test
    fun `agenda ids are unique`() {
        assertEquals(agendas.size, agendas.map { it.id }.distinct().size)
    }

    @Test
    fun `the deck has 50 cards with and without Prophecy of Kings`() {
        assertEquals(50, agendas.count { it.box == Box.Base })
        assertEquals(50, agendas.count { !it.removedWithPok })
    }

    @Test
    fun `Prophecy of Kings removes 13 base cards and adds 13`() {
        assertEquals(13, agendas.count { it.removedWithPok && it.box == Box.Base })
        assertEquals(13, agendas.count { it.box == Box.ProphecyOfKings })
        assertEquals(0, agendas.count { it.removedWithPok && it.box != Box.Base })
    }

    @Test
    fun `a replaced card points at its Prophecy of Kings namesake`() {
        for (old in agendas.filter { it.supersededBy != null }) {
            val new = byId.getValue(assertNotNull(old.supersededBy).value)
            assertEquals(old.name, new.name)
            assertEquals(Box.ProphecyOfKings, new.box)
            assertTrue(old.removedWithPok)
        }
    }

    @Test
    fun `only laws stay in play`() {
        assertTrue(agendas.filter { it.lawPlacement != null }.all { it.type == AgendaType.Law })
        assertTrue(agendas.filter { it.type == AgendaType.Law }.all { it.lawPlacement != null })
    }

    @Test
    fun `planet restrictions belong to planet elections`() {
        val restricted = agendas.filter { it.planetTrait != null || it.planetExcludes.isNotEmpty() }
        assertTrue(restricted.all { it.outcome == AgendaOutcome.ElectPlanet })
        assertEquals(PlanetTrait.Hazardous, byId.getValue("core_mining").planetTrait)
        assertNull(byId.getValue("disarmament").planetTrait)
        assertEquals(
            listOf(PlanetExclusion.HomeSystem, PlanetExclusion.MecatolRex),
            byId.getValue("redistribution").planetExcludes,
        )
    }

    @Test
    fun `every card that grants points names its source`() {
        assertTrue(agendas.filter { it.grantsVp }.all { it.vpSourceId != null })
    }

    @Test
    fun `summaries are one short line`() {
        assertTrue(agendas.all { it.summary.isNotBlank() && it.summary.length <= 200 && '\n' !in it.summary })
    }
}
