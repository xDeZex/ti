package orrery.galaxy

import kotlin.test.Test
import kotlin.test.assertEquals

class HexTest {
    @Test
    fun `a ring is the distance from the centre`() {
        assertEquals(0, Hex(0, 0).ring)
        assertEquals(1, Hex(1, -1).ring)
        assertEquals(3, Hex(2, 1).ring)
    }
}
