package orrery.game.log

import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import org.junit.Test
import orrery.game.event.ActiveSeatSet
import orrery.game.event.PassedSet
import orrery.game.round.Phase
import orrery.game.round.activeSeat
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.CLEO
import orrery.testkit.DAN
import orrery.testkit.game

class CorrectionsTest {
    @Test
    fun `the turn is given to another seat`() {
        val play = game(seats = 3)
        assertEquals(listOf(ActiveSeatSet(CLEO)), play.state.setActiveSeat(CLEO))

        play.act { setActiveSeat(CLEO) }

        assertEquals(CLEO, play.state.activeSeat())
    }

    @Test
    fun `a seat passes and comes back by correction`() {
        val play = game(seats = 3)
        assertEquals(listOf(PassedSet(ANNA, true)), play.state.setPassed(ANNA, true))

        play.act { setPassed(ANNA, true) }
        assertEquals(BEN, play.state.activeSeat())
        assertEquals(listOf(PassedSet(ANNA, false)), play.state.setPassed(ANNA, false))

        play.act { setPassed(ANNA, false) }
        assertEquals(emptySet(), play.state.round.passed)
    }

    @Test
    fun `passing the seat that played its card by correction leaves the next one a fresh turn`() {
        val play = game(seats = 3, startIn = Phase.Strategy) {
            pick(1, 2, 3, 4, 5, 6)
            startActionPhase()
        }
        val first = play.state.activeSeat()!!
        play.play(1)
        assertEquals(true, play.state.round.playedThisTurn)

        play.act { setPassed(first, true) }

        assertEquals(false, play.state.round.playedThisTurn)
        assertEquals(null, play.state.round.strategicAction)
        assertNotEquals(first, play.state.activeSeat())
    }

    @Test
    fun `what would change nothing gives nothing`() {
        val play = game(seats = 3)
        play.act { setPassed(BEN, true) }

        assertEquals(emptyList(), play.state.setActiveSeat(ANNA))
        assertEquals(emptyList(), play.state.setActiveSeat(BEN))
        assertEquals(emptyList(), play.state.setActiveSeat(DAN))
        assertEquals(emptyList(), play.state.setPassed(BEN, true))
        assertEquals(emptyList(), play.state.setPassed(CLEO, false))
        assertEquals(emptyList(), play.state.setPassed(DAN, true))
    }

    @Test
    fun `turns are not corrected outside the action phase`() {
        val state = game(seats = 3, startIn = Phase.Strategy).state

        assertEquals(emptyList(), state.setActiveSeat(BEN))
        assertEquals(emptyList(), state.setPassed(BEN, true))
    }

    @Test
    fun `turns are not corrected once the game is over`() {
        val play = game(seats = 3)
        play.endGame(ANNA)

        assertEquals(emptyList(), play.state.setActiveSeat(BEN))
        assertEquals(emptyList(), play.state.setPassed(BEN, true))
    }
}
