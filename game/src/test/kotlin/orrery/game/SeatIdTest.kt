package orrery.game

import kotlin.test.Test
import kotlin.test.assertEquals

class SeatIdTest {
    @Test
    fun `the seat after the last is the first`() {
        assertEquals(SeatId(0), SeatId(5).clockwise(seats = 6))
    }
}
