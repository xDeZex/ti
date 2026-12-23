package orrery.catalog

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlanetTest {
    private val planets = Catalog.load().planets
    private val byId = planets.associateBy { it.id.value }

    @Test
    fun `planet ids are unique`() {
        val ids = planets.map { it.id }
        assertEquals(ids.distinct(), ids)
    }

    @Test
    fun `Jord is the Sol home planet`() {
        val jord = byId.getValue("jord")
        assertEquals(4, jord.resources)
        assertEquals(2, jord.influence)
        assertEquals(FactionId("sol"), jord.factionHome)
        assertEquals(TileId("01"), jord.tileId)
    }

    @Test
    fun `Tiamat has a double cybernetic specialty`() {
        assertEquals(listOf(TechSpecialty.Yellow, TechSpecialty.Yellow), byId.getValue("tiamat").techSpecialty)
    }

    @Test
    fun `a planet token sits on no tile`() {
        assertNull(byId.getValue("mirage").tileId)
    }

    @Test
    fun `values are within what is printed`() {
        assertTrue(planets.all { it.resources in 0..5 && it.influence in 0..6 })
    }

    @Test
    fun `exactly the legendary planets have a legendary ability`() {
        assertTrue(planets.all { it.legendary == (it.legendaryAbility != null) })
    }

    @Test
    fun `home planets have no trait`() {
        assertTrue(planets.filter { it.factionHome != null }.all { it.traits.isEmpty() })
    }

    @Test
    fun `a planet on a tile is listed by that tile`() {
        val tiles = Catalog.load().systems.associateBy { it.tileId }
        planets.forEach { planet ->
            val tileId = planet.tileId ?: return@forEach
            assertTrue(planet.id in tiles.getValue(tileId).planets, planet.id.value)
        }
    }
}
