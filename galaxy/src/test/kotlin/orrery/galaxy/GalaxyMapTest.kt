package orrery.galaxy

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import orrery.catalog.Catalog

class GalaxyMapTest {
    private val atlas = Atlas(Catalog.load())

    @Test
    fun `Mecatol is in the centre when the string leaves it out`() {
        val spaces = atlas.parseMapString("46 21 47").spaces

        assertEquals(listOf("18", "46", "21", "47", null), spaces.take(5).map { it.tile })
        assertEquals(37, spaces.size)
    }

    @Test
    fun `an explicit centre is not read as a ring one tile`() {
        for ((written, centre) in listOf("18" to "18", "112" to "112", "{18}" to "18", "{112}" to "112")) {
            val spaces = atlas.parseMapString("$written,46").spaces

            assertEquals(listOf(centre, "46"), spaces.take(2).map { it.tile }, written)
        }
    }

    @Test
    fun `spaces run clockwise from the top of each ring`() {
        val expected = listOf(
            0 to 0,
            0 to -1, 1 to -1, 1 to 0, 0 to 1, -1 to 1, -1 to 0,
            0 to -2, 1 to -2, 2 to -2, 2 to -1, 2 to 0, 1 to 1,
            0 to 2, -1 to 2, -2 to 2, -2 to 1, -2 to 0, -1 to -1,
            0 to -3, 1 to -3, 2 to -3, 3 to -3, 3 to -2, 3 to -1,
            3 to 0, 2 to 1, 1 to 2, 0 to 3, -1 to 3, -2 to 3,
            -3 to 3, -3 to 2, -3 to 1, -3 to 0, -2 to -1, -1 to -2,
        ).map { (q, r) -> Hex(q, r) }

        val spaces = atlas.parseMapString("18").spaces

        assertEquals(expected, spaces.map { it.hex })
        assertEquals((0..36).toList(), spaces.map { it.index })
    }

    @Test
    fun `a published preset lands tile by tile with homes left open`() {
        val preset = "18,46,21,47,49,50,45,36,27,20,44,28,37,39,41,33,35,24,23,0,26,42,0,34,25," +
            "0,22,32,0,38,31,0,48,40,0,30,43"

        val spaces = atlas.parseMapString(preset).spaces

        assertEquals(37, spaces.size)
        assertEquals("46", spaces[1].tile)
        assertEquals("43", spaces[36].tile)
        assertEquals(listOf(19, 22, 25, 28, 31, 34), spaces.filter { it.tile == null }.map { it.index })
    }

    @Test
    fun `an empty place holds no tile`() {
        assertNull(atlas.parseMapString("-1 46").spaces[1].tile)
    }

    @Test
    fun `a longer string adds a fourth ring and drops what does not fit`() {
        val spaces = atlas.parseMapString(List(80) { "46" }.joinToString(" ")).spaces

        assertEquals(61, spaces.size)
        assertEquals(Hex(0, -4), spaces[37].hex)
        assertEquals(61, spaces.map { it.hex }.toSet().size)
        assertEquals(4, spaces.maxOf { it.hex.ring })
    }

    @Test
    fun `blank text is no map`() {
        assertEquals(emptyList(), atlas.parseMapString(" \n , ").spaces)
    }
}
