package orrery.galaxy

import kotlin.test.Test
import kotlin.test.assertEquals
import orrery.catalog.Catalog

class HomesTest {
    private val atlas = Atlas(Catalog.load())

    private fun GalaxyMap.seats() = spaces.mapNotNull { space -> seatAt(space.index, atlas)?.let { it to space } }

    @Test
    fun `a published preset leaves exactly the six home places open`() {
        val map = atlas.parseMapString(
            "18,46,21,47,49,50,45,36,27,20,44,28,37,39,41,33,35,24,23,0,26,42,0,34,25," +
                "0,22,32,0,38,31,0,48,40,0,30,43",
        )

        assertEquals((1..6).toList(), map.seats().map { it.first })
        assertEquals(map.spaces.filter { it.tile == null }, map.seats().map { it.second })
    }

    @Test
    fun `seats run clockwise from the top of the outer ring`() {
        assertEquals(
            listOf(Hex(0, -3), Hex(3, -3), Hex(3, 0), Hex(0, 3), Hex(-3, 3), Hex(-3, 0)),
            atlas.parseMapString("18").seats().map { it.second.hex },
        )
    }

    @Test
    fun `a place is a home place only when it is empty or holds a faction's home system`() {
        fun seatsWith(token: String) = atlas.parseMapString("18 ${"0 ".repeat(18)}$token").seats().map { it.first }

        assertEquals((1..6).toList(), seatsWith("0"))
        assertEquals((1..6).toList(), seatsWith("-1"))
        assertEquals((1..6).toList(), seatsWith("05"))
        assertEquals((2..6).toList(), seatsWith("46"))
        assertEquals((2..6).toList(), seatsWith("999"))
    }

    @Test
    fun `a four ring board has no home places`() {
        assertEquals(emptyList(), atlas.parseMapString(List(40) { "46" }.joinToString()).seats())
    }
}
