package orrery.catalog

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SystemTileTest {
    private val catalog = Catalog.load()
    private val systems = catalog.systems
    private val byId = systems.associateBy { it.tileId.value }

    @Test
    fun `tile ids are unique`() {
        val ids = systems.map { it.tileId }
        assertEquals(ids.distinct(), ids)
    }

    @Test
    fun `tile 18 is Mecatol Rex`() {
        val mecatol = byId.getValue("18")
        assertEquals(SystemType.Mecatol, mecatol.type)
        assertEquals(listOf(PlanetId("mr")), mecatol.planets)
    }

    @Test
    fun `the unlocked Wormhole Nexus has three wormholes`() {
        assertEquals(setOf(Wormhole.Alpha, Wormhole.Beta, Wormhole.Gamma), byId.getValue("82b").wormholes.toSet())
    }

    @Test
    fun `every planet on a tile is known and points back to it`() {
        val planets = catalog.planets.associateBy { it.id }
        systems.forEach { system ->
            system.planets.forEach { id -> assertEquals(system.tileId, planets.getValue(id).tileId, id.value) }
        }
    }

    @Test
    fun `home planets and their tile name the same faction`() {
        val planets = catalog.planets.associateBy { it.id }
        assertTrue(
            systems.all { system ->
                system.planets.all { planets.getValue(it).factionHome == system.factionHome }
            },
        )
    }
}
