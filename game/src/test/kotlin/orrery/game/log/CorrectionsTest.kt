package orrery.game.log

import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import org.junit.Test
import orrery.catalog.StrategyCardId
import orrery.game.event.ActiveSeatSet
import orrery.game.event.Passed
import orrery.game.event.PassedSet
import orrery.game.event.TurnKept
import orrery.game.round.Phase
import orrery.game.round.activeSeat
import orrery.game.round.secondariesOwed
import orrery.game.round.speakerOwed
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.CLEO
import orrery.testkit.DAN
import orrery.testkit.Script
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
        assertEquals(listOf(PassedSet(ANNA, false), TurnKept(BEN)), play.state.setPassed(ANNA, false))

        play.act { setPassed(ANNA, false) }
        assertEquals(emptySet(), play.state.round.passed)
        assertEquals(BEN, play.state.activeSeat())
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
    fun `a seat put back in does not take the turn from the seat that has it`() {
        // Order Anna 1, Ben 2, Cleo 3, Dan 4. Ben passed in lap one. In lap two Cleo is resolving Politics.
        val play = game(seats = 4, startIn = Phase.Strategy) {
            pick(1, 2, 3, 4, 5, 6, 7, 8)
            startActionPhase()
            endTurn()
            act { listOf(Passed(BEN)) }
            endTurn()
            endTurn()
            endTurn()
            play(3)
            follow(DAN)
        }
        assertEquals(CLEO, play.state.activeSeat())
        val owed = play.state.secondariesOwed()
        assertEquals(listOf(PassedSet(BEN, false), TurnKept(CLEO)), play.state.setPassed(BEN, false))

        play.act { setPassed(BEN, false) }

        assertEquals(CLEO, play.state.activeSeat())
        assertEquals(StrategyCardId("politics"), play.state.round.strategicAction?.card)
        assertEquals(owed, play.state.secondariesOwed())
        assertEquals(true, play.state.speakerOwed())
    }

    @Test
    fun `a seat put back in where the turn would not move keeps none`() {
        val play = game(seats = 3) { act { setPassed(CLEO, true) } }

        assertEquals(listOf(PassedSet(CLEO, false)), play.state.setPassed(CLEO, false))
    }

    /** Ben and Cleo are out, and Anna has played her card: Anna's turn is the only one left. */
    private fun lastTurnPlayed(play: Script.() -> Unit = {}) = game(seats = 3, startIn = Phase.Strategy) {
        pick(1, 2, 3, 4, 5, 6)
        startActionPhase()
        act { setPassed(BEN, true) }
        act { setPassed(CLEO, true) }
        play(1)
        everyonesDone()
        play()
    }

    @Test
    fun `a seat put back in after everyone has passed gets a fresh turn`() {
        val play = lastTurnPlayed { act { setPassed(ANNA, true) } }
        assertEquals(null, play.state.activeSeat())

        play.act { setPassed(BEN, false) }

        assertEquals(BEN, play.state.activeSeat())
        assertEquals(false, play.state.round.playedThisTurn)
    }

    @Test
    fun `the last seat marked as passed by mistake comes back to the turn it had`() {
        val done = lastTurnPlayed()
        val open = game(seats = 3, startIn = Phase.Strategy) {
            pick(1, 2, 3, 4, 5, 6)
            startActionPhase()
            act { setPassed(BEN, true) }
            act { setPassed(CLEO, true) }
            play(1)
            follow(BEN)
        }
        for (play in listOf(done, open)) {
            val before = play.state.round

            play.act { setPassed(ANNA, true) }
            play.act { setPassed(ANNA, false) }

            assertEquals(ANNA, play.state.activeSeat())
            assertEquals(true, play.state.round.playedThisTurn)
            assertEquals(before.strategicAction, play.state.round.strategicAction)
        }
    }

    @Test
    fun `a seat put back in after the last one was eliminated gets a fresh turn`() {
        val play = lastTurnPlayed { act { setEliminated(ANNA, true) } }
        assertEquals(null, play.state.activeSeat())

        play.act { setPassed(BEN, false) }

        assertEquals(BEN, play.state.activeSeat())
        assertEquals(false, play.state.round.playedThisTurn)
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
