package orrery.catalog

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MapLayoutTest {
    private val layout = Catalog.load().mapLayouts.single { it.id == MapLayoutId("standard-6p") }
    private val byId = layout.positions.associateBy { it.id }

    @Test
    fun `the six player galaxy is a centre and three rings`() {
        assertEquals((0..36).toList(), layout.positions.map { it.mapIndex })
        assertEquals(layout.positions.size, byId.size)
        assertEquals(mapOf(0 to 1, 1 to 6, 2 to 12, 3 to 18), layout.positions.groupingBy { it.ring }.eachCount())
    }

    @Test
    fun `cube coordinates sum to zero and give the ring`() {
        layout.positions.forEach {
            assertEquals(0, it.q + it.r + it.s, it.id.value)
            assertEquals(it.ring, maxOf(abs(it.q), abs(it.r), abs(it.s)), it.id.value)
        }
    }

    @Test
    fun `neighbours are one step away and point back`() {
        val steps = listOf(0 to -1, 1 to -1, 1 to 0, 0 to 1, -1 to 1, -1 to 0)
        val at = layout.positions.associate { (it.q to it.r) to it.id }
        layout.positions.forEach { position ->
            val expected = steps.map { (q, r) -> at[position.q + q to position.r + r] }
            assertEquals(expected, position.neighbours, position.id.value)
            position.neighbours.forEachIndexed { side, id ->
                if (id != null) assertEquals(position.id, byId.getValue(id).neighbours[(side + 3) % 6])
            }
        }
    }

    @Test
    fun `each seat has its own home in the outer ring`() {
        assertEquals((1..6).toList(), layout.seats.map { it.seat })
        layout.seats.forEach {
            val home = byId.getValue(it.homePositionId)
            assertEquals(MapLayout.Role.Home, home.role)
            assertEquals(it.seat, home.seat)
            assertEquals(it.homeMapIndex, home.mapIndex)
            assertEquals(layout.rings, home.ring)
        }
        assertEquals(6, layout.positions.count { it.role == MapLayout.Role.Home })
        assertNull(byId.getValue(MapPositionId("000")).seat)
    }

    @Test
    fun `the slices share out every other system once`() {
        val dealt = layout.seats.flatMap { it.slice.values }
        val systems = layout.positions.filter { it.role == MapLayout.Role.System }.map { it.id }
        assertEquals(30, dealt.size)
        assertEquals(systems.toSet(), dealt.toSet())
        assertTrue(layout.seats.all { it.slice.keys.toList() == layout.sliceOrder })
    }
}
