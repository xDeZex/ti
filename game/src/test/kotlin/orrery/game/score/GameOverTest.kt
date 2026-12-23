package orrery.game.score

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import orrery.game.SeatId
import orrery.game.event.Passed
import orrery.game.event.PhaseEntered
import orrery.game.event.TurnEnded
import orrery.game.log.summary
import orrery.game.round.Phase
import orrery.game.round.activeSeat
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.game

class GameOverTest {
    @Test
    fun `ending names the winner and leaves the phase, and reopening continues`() {
        val play = game(seats = 3) { endTurn() }
        val round = play.state.round
        play.endGame(BEN)
        assertTrue(play.state.isOver())
        assertEquals(BEN, play.state.score.winner)
        assertEquals(round, play.state.round)
        assertEquals("Ben won", summary(game(seats = 3).state, play.log.undoable!!))

        play.reopen()
        assertFalse(play.state.isOver())
        assertNull(play.state.score.winner)
        assertEquals(round, play.state.round)
        assertEquals(BEN, play.state.activeSeat())
        assertEquals("Game reopened", summary(play.state, play.log.undoable!!))
    }

    @Test
    fun `once over nobody is active and the round stands still`() {
        val play = game(seats = 3) { endGame(ANNA) }
        val round = play.state.round
        assertNull(play.state.activeSeat())
        play.endTurn()
        play.pass()
        play.nextRound()
        assertEquals(2, play.log.records.size)
        play.act { listOf(TurnEnded(ANNA), Passed(ANNA)) }
        play.act { listOf(PhaseEntered(Phase.Status)) }
        assertEquals(round, play.state.round)
    }

    @Test
    fun `a game ends once, for a seat at the table, and only an ended one reopens`() {
        val play = game(seats = 3) { reopen() }
        assertEquals(1, play.log.records.size)
        play.endGame(SeatId(7))
        play.endGame(ANNA)
        play.endGame(BEN)
        assertEquals(ANNA, play.state.score.winner)
        assertEquals(2, play.log.records.size)
    }

    @Test
    fun `a point given after the end keeps the winner`() {
        val play = game(seats = 3) {
            endGame(ANNA)
            points(BEN, 1)
        }
        assertEquals(ANNA, play.state.score.winner)
    }
}
