package orrery.game.round

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import orrery.game.log.summary
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.CLEO
import orrery.testkit.game

class TurnsTest {
    @Test
    fun `turns go clockwise from the speaker`() {
        val play = game(seats = 3, speaker = BEN)
        val turns = List(4) { play.state.activeSeat().also { play.endTurn() } }
        assertEquals(listOf(BEN, CLEO, ANNA, BEN), turns)
    }

    @Test
    fun `a seat that passed is skipped and the last one keeps the turn`() {
        val play = game(seats = 3) {
            pass()
            endTurn()
        }
        assertEquals(CLEO, play.state.activeSeat())
        assertEquals(BEN, play.state.nextSeat())
        play.pass()
        play.endTurn()
        assertEquals(BEN, play.state.activeSeat())
        assertNull(play.state.nextSeat())
    }

    @Test
    fun `after the last pass nobody is active until the next round`() {
        val play = game(seats = 3) { repeat(3) { pass() } }
        assertNull(play.state.activeSeat())
        play.nextRound()
        assertEquals(2, play.state.round.number)
        assertEquals(ANNA, play.state.activeSeat())
        assertEquals("Round 2 began", summary(play.state.copy(round = RoundState()), play.log.undoable!!))
    }
}
