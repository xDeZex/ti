package orrery.game.setup

import kotlin.test.Test
import kotlin.test.assertEquals
import orrery.catalog.FactionId
import orrery.game.SeatId
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.CLEO
import orrery.testkit.DAN

class TableTest {
    private val seats = defaultSeats(4)

    @Test
    fun `a moved seat takes its new place and ids follow the places`() {
        val moved = seats.movedTo(ANNA, 2)
        assertEquals(listOf("Player 2", "Player 3", "Player 1", "Player 4"), moved.map { it.name })
        assertEquals((0..3).map(::SeatId), moved.map { it.id })
        assertEquals(listOf("Player 4", "Player 1"), seats.movedTo(DAN, -3).map { it.name }.take(2))
        assertEquals(seats, seats.movedTo(SeatId(9), 1))
    }

    @Test
    fun `a chosen seat is followed through a move`() {
        assertEquals(CLEO, ANNA.afterMove(ANNA, 2, seats = 4))
        assertEquals(ANNA, BEN.afterMove(ANNA, 2, seats = 4))
        assertEquals(DAN, DAN.afterMove(ANNA, 2, seats = 4))
    }

    @Test
    fun `the same group keeps names and colours and no factions`() {
        val last = seats.map { it.copy(faction = FactionId("sol")) }
        assertEquals(seats, last.sameGroup())
    }
}
