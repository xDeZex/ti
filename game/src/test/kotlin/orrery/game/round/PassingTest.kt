package orrery.game.round

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import orrery.catalog.ObjectiveId
import orrery.game.SeatId
import orrery.game.clock.seatTime
import orrery.game.event.ActiveSeatSet
import orrery.game.event.PassedSet
import orrery.game.log.returnToRound
import orrery.game.log.setEliminated
import orrery.game.log.statusTouched
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.CLEO
import orrery.testkit.DAN
import orrery.testkit.Script
import orrery.testkit.game

class PassingTest {
    private fun Script.turnTo(seat: SeatId) = act { listOf(ActiveSeatSet(seat)) }

    private fun Script.setPassed(seat: SeatId, passed: Boolean = true) = act { listOf(PassedSet(seat, passed)) }

    @Test
    fun `passing with an unplayed card is advised against until both cards are played`() {
        val table = game(seats = 3, startIn = Phase.Strategy) {
            pick(1, 2, 3, 4, 5, 6)
            startActionPhase()
        }
        assertEquals(listOf("unplayed-card"), table.advice { pass() }.distinct())
        table.play(1)
        table.everyonesDone()
        repeat(3) { table.endTurn() }
        assertEquals(listOf("unplayed-card"), table.advice { pass() })
        table.play(4)
        table.everyonesDone()
        repeat(3) { table.endTurn() }
        assertEquals(emptyList(), table.advice { pass() })
    }

    @Test
    fun `passing without cards is not advised against`() {
        assertEquals(emptyList(), game(seats = 3).advice { pass() })
    }

    @Test
    fun `passing in the turn a strategy card was played is advised against, but not in the next`() {
        val play = game(seats = 3, startIn = Phase.Strategy) {
            pick(1, 2, 3, 4, 5, 6)
            startActionPhase()
            play(1)
            everyonesDone()
        }

        assertTrue("passed-after-action" in play.advice { pass() })
        repeat(3) { play.endTurn() }
        assertTrue("passed-after-action" !in play.advice { pass() })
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

    @Test
    fun `a seat back in the round after the last pass plays on alone until it passes again`() {
        val table = game(seats = 3, startIn = Phase.Strategy) {
            pick(1, 2, 3, 4, 5, 6)
            startActionPhase()
            play(1)
            everyonesDone()
            everyonePasses()
        }
        val before = table.state.round
        assertEquals(emptyList(), table.advice { returnToRound(BEN) })
        val records = table.log.records.size
        table.act { returnToRound(BEN) }
        val back = table.state.round
        assertEquals(records + 1, table.log.records.size)
        assertEquals(Phase.Action, back.phase)
        assertEquals(BEN, table.state.activeSeat())
        assertNull(table.state.nextSeat())
        assertEquals(setOf(ANNA, CLEO), back.passed)
        assertEquals(before.number, back.number)
        assertEquals(before.picks, back.picks)
        assertEquals(before.played, back.played)
        assertEquals(before.tradeGoods, back.tradeGoods)
        assertEquals(before.turnsEnded, back.turnsEnded)

        table.endTurn()
        assertEquals(BEN, table.state.activeSeat())
        table.pass()
        assertEquals(Phase.Status, table.state.round.phase)
        assertEquals(emptySet(), table.state.round.passed)
        assertEquals(StatusStep.entries, table.state.stepsToDo())
    }

    @Test
    fun `the time after a seat is back in is its own, and one undo takes it out again`() {
        val table = game(seats = 3) { everyonePasses() }
        val before = table.state.seatTime(BEN, table.now)
        table.act { returnToRound(BEN) }
        assertEquals(before, table.state.seatTime(BEN, table.now - 1_000))
        assertEquals(before + 5_000, table.state.seatTime(BEN, table.now + 4_000))
        table.undo()
        assertEquals(Phase.Status, table.state.round.phase)
        assertEquals(emptySet(), table.state.round.passed)
        table.redo()
        assertEquals(BEN, table.state.activeSeat())
    }

    @Test
    fun `an eliminated seat is neither put back nor marked as passed`() {
        val table = game(seats = 4) {
            act { setEliminated(CLEO, true) }
            everyonePasses()
        }
        assertEquals(emptyList(), table.state.returnToRound(CLEO))
        table.act { returnToRound(DAN) }
        assertEquals(setOf(ANNA, BEN), table.state.round.passed)
        assertEquals(DAN, table.state.activeSeat())
    }

    @Test
    fun `a seat back in starts a fresh turn when everyone passed by correction after a strategy card`() {
        val table = game(seats = 3, startIn = Phase.Strategy) {
            pick(1, 2, 3, 4, 5, 6)
            startActionPhase()
            play(1)
            everyonesDone()
            listOf(ANNA, BEN, CLEO).forEach { setPassed(it) }
            act { startStatusPhase() }
            act { returnToRound(ANNA) }
        }
        assertEquals(ANNA, table.state.activeSeat())
        assertTrue("passed-after-action" !in table.advice { pass() })
    }

    @Test
    fun `nobody is put back outside the status phase, after a step or a score, or once the game is over`() {
        assertEquals(emptyList(), game(seats = 3) { pass() }.state.returnToRound(ANNA))

        val stepped = game(seats = 3) {
            everyonePasses()
            act { finishStep(StatusStep.DrawActionCards) }
        }
        assertTrue(stepped.state.statusTouched())
        assertEquals(emptyList(), stepped.state.returnToRound(ANNA))

        val scored = game(seats = 3) { everyonePasses() }
        val objective: ObjectiveId = scored.state.setup.ruleset.objectives().first().id
        assertFalse(scored.state.statusTouched())
        scored.score(BEN, objective)
        assertTrue(scored.state.statusTouched())
        assertEquals(emptyList(), scored.state.returnToRound(ANNA))
        scored.score(BEN, objective)
        assertTrue(scored.state.returnToRound(ANNA).isNotEmpty())

        val over = game(seats = 3) {
            everyonePasses()
            endGame(ANNA)
        }
        assertEquals(emptyList(), over.state.returnToRound(ANNA))
    }
}
