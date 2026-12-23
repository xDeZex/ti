package orrery.game.round

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import orrery.game.event.GameEvent
import orrery.game.event.Passed
import orrery.game.event.TurnEnded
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
        assertEquals(ANNA, play.state.pickingSeat())
        assertEquals("Round 2 began", summary(play.state.copy(round = RoundState()), play.log.undoable!!))
    }

    @Test
    fun `only the seat the screen showed can end its turn or pass`() {
        val play = game(seats = 3) { endTurn() }
        assertEquals(emptyList(), play.state.endTurn(ANNA))
        assertEquals(emptyList(), play.state.pass(ANNA))
        assertEquals(listOf<GameEvent>(TurnEnded(BEN)), play.state.endTurn(BEN))
        assertEquals(listOf<GameEvent>(Passed(BEN)), play.state.pass(BEN))
    }

    @Test
    fun `the next round starts once, and only when everyone has passed`() {
        val play = game(seats = 3)
        assertEquals(emptyList(), play.state.nextRound())
        repeat(3) { play.pass() }
        play.nextRound()
        play.nextRound()
        assertEquals(2, play.state.round.number)
        val picking = play.state.copy(round = RoundState())
        assertEquals(emptyList(), picking.nextRound())
    }
}
