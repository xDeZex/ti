package orrery.galaxy

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import orrery.catalog.Catalog

class AtlasTest {
    private val atlas = Atlas(Catalog.load())

    @Test
    fun `the Mecatol tile carries its planet`() {
        val planet = assertNotNull(atlas["18"]).planets.single()

        assertEquals("Mecatol Rex", planet.name)
        assertEquals(1, planet.resources)
        assertEquals(6, planet.influence)
    }

    @Test
    fun `space stations are kept apart from planets`() {
        val tile = assertNotNull(atlas["92"])

        assertEquals(listOf("Ordinian"), tile.planets.map { it.name })
        assertEquals(listOf("Revelation"), tile.spaceStations.map { it.name })
    }

    @Test
    fun `a home system names its faction`() {
        assertEquals("The Arborec", assertNotNull(atlas["05"]).homeFaction)
        assertNull(assertNotNull(atlas["18"]).homeFaction)
    }

    @Test
    fun `a tile number may be written without its leading zero`() {
        assertEquals("01", assertNotNull(atlas["1"]).id)
        assertEquals(atlas["01"], atlas["1"])
    }

    @Test
    fun `a two-sided tile is found with or without a rotation`() {
        assertEquals("83a", assertNotNull(atlas["83A"]).id)
        assertEquals("83a", assertNotNull(atlas["83A60"]).id)
    }

    @Test
    fun `an unknown id has no tile`() {
        for (id in listOf("999", "18A", "nonsense", "", "99999999999999999999")) {
            assertNull(atlas[id], id)
        }
    }
}
