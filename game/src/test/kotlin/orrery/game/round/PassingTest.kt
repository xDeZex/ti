package orrery.game.round

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import orrery.game.SeatId
import orrery.game.event.ActiveSeatSet
import orrery.game.event.PassedSet
import orrery.game.log.advise
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.CLEO
import orrery.testkit.Script
import orrery.testkit.game

class PassingTest {
    private fun Script.passAdvice() = advise(state, state.setup.ruleset, state.pass()).map { it.code }

    private fun Script.turnTo(seat: SeatId) = act { listOf(ActiveSeatSet(seat)) }

    private fun Script.setPassed(seat: SeatId, passed: Boolean = true) = act { listOf(PassedSet(seat, passed)) }

    @Test
    fun `passing with an unplayed card is advised against until both cards are played`() {
        val table = game(seats = 3, startIn = Phase.Strategy) {
            pick(1, 2, 3, 4, 5, 6)
            startActionPhase()
        }
        assertEquals(listOf("unplayed-card"), table.passAdvice().distinct())
        table.play(1)
        table.everyonesDone()
        repeat(3) { table.endTurn() }
        assertEquals(listOf("unplayed-card"), table.passAdvice())
        table.play(4)
        table.everyonesDone()
        repeat(3) { table.endTurn() }
        assertEquals(emptyList(), table.passAdvice())
    }

    @Test
    fun `passing without cards is not advised against`() {
        assertEquals(emptyList(), game(seats = 3).passAdvice())
    }

    @Test
    fun `passing in the turn a strategy card was played is advised against, but not in the next`() {
        val play = game(seats = 3, startIn = Phase.Strategy) {
            pick(1, 2, 3, 4, 5, 6)
            startActionPhase()
            play(1)
            everyonesDone()
        }

        assertTrue("passed-after-action" in play.passAdvice())
        repeat(3) { play.endTurn() }
        assertTrue("passed-after-action" !in play.passAdvice())
    }

    @Test
    fun `an advised pass still happens`() {
        val table = game(seats = 3, startIn = Phase.Strategy) {
            pick(1, 2, 3, 4, 5, 6)
            startActionPhase()
            pass()
        }
        assertEquals(setOf(ANNA), table.state.round.passed)
        assertEquals(BEN, table.state.activeSeat())
    }

    @Test
    fun `the last pass leads to the status phase in one act`() {
        val table = game(seats = 3) {
            pass()
            pass()
        }
        assertEquals(Phase.Action, table.state.round.phase)
        val records = table.log.records.size
        table.pass()
        assertEquals(records + 1, table.log.records.size)
        assertEquals(Phase.Status, table.state.round.phase)
        assertNull(table.state.activeSeat())
    }

    @Test
    fun `one undo of the last pass brings back the action phase and whose turn it was`() {
        val table = game(seats = 3) {
            pass()
            endTurn()
            pass()
        }
        assertEquals(BEN, table.state.activeSeat())
        table.pass()
        table.undo()
        assertEquals(Phase.Action, table.state.round.phase)
        assertEquals(BEN, table.state.activeSeat())
        assertEquals(setOf(ANNA, CLEO), table.state.round.passed)
        table.redo()
        assertEquals(Phase.Status, table.state.round.phase)
    }

    @Test
    fun `a corrected active seat takes the turn and play goes on from there`() {
        val table = game(seats = 3) { turnTo(CLEO) }
        assertEquals(CLEO, table.state.activeSeat())
        table.endTurn()
        assertEquals(ANNA, table.state.activeSeat())
    }

    @Test
    fun `the turn cannot be given to a seat that has passed`() {
        val table = game(seats = 3) {
            pass()
            turnTo(ANNA)
        }
        assertEquals(BEN, table.state.activeSeat())
    }

    @Test
    fun `correcting the active seat closes the strategic action`() {
        val table = game(seats = 3, startIn = Phase.Strategy) {
            pick(1, 2, 3, 4, 5, 6)
            startActionPhase()
            play(1)
            turnTo(CLEO)
        }
        assertNull(table.state.round.strategicAction)
        assertEquals(CLEO, table.state.activeSeat())
    }

    @Test
    fun `marking the active seat as passed hands the turn on`() {
        val table = game(seats = 3) {
            endTurn()
            setPassed(BEN)
        }
        assertEquals(CLEO, table.state.activeSeat())
    }

    @Test
    fun `marking a seat that was given the turn as passed takes the turn from it`() {
        val table = game(seats = 3) {
            turnTo(CLEO)
            setPassed(CLEO)
        }
        assertEquals(ANNA, table.state.activeSeat())
    }

    @Test
    fun `a seat put back in the round takes turns again`() {
        val table = game(seats = 3) {
            pass()
            setPassed(ANNA, false)
            endTurn()
            endTurn()
        }
        assertEquals(emptySet(), table.state.round.passed)
        assertEquals(ANNA, table.state.activeSeat())
    }

    @Test
    fun `everyone passed by correction leaves the action phase until the status phase is started`() {
        val table = game(seats = 3) { listOf(ANNA, BEN, CLEO).forEach { setPassed(it) } }
        assertEquals(Phase.Action, table.state.round.phase)
        assertNull(table.state.activeSeat())
        table.act { startStatusPhase() }
        assertEquals(Phase.Status, table.state.round.phase)
    }

    @Test
    fun `passes are forgotten in the next round`() {
        val table = game(seats = 3) {
            repeat(3) { pass() }
            nextRound()
        }
        assertEquals(emptySet(), table.state.round.passed)
    }
}
