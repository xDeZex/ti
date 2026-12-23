package orrery.game.score

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import orrery.catalog.ObjectiveId
import orrery.game.GrantId
import orrery.game.SeatId
import orrery.game.event.GameEvent
import orrery.game.event.PhaseEntered
import orrery.game.event.RulesetEdited
import orrery.game.event.VpGranted
import orrery.game.log.GameState
import orrery.game.log.summary
import orrery.game.round.Phase
import orrery.testkit.ANNA
import orrery.testkit.BASE_GAME
import orrery.testkit.BEN
import orrery.testkit.CLEO
import orrery.testkit.DAN
import orrery.testkit.Script
import orrery.testkit.game

private val STAGE_ONE = listOf("corner", "develop", "diversify", "monument", "expand_borders").map(::ObjectiveId)
private val STAGE_TWO = listOf(
    "centralize_trade",
    "conquer",
    "brain_trust",
    "golden_age",
    "galvanize",
).map(::ObjectiveId)

/** One act that takes every seat of [seats] by hand to ten. */
private fun GameState.tenEach(seats: List<SeatId>): List<GameEvent> =
    seats.mapIndexed { index, seat -> VpGranted(nextGrant().plus(index), seat, VpSource.Manual(), 10) }

private fun GrantId.plus(more: Int) = GrantId(number + more)

private fun Script.enter(phase: Phase) = act { listOf(PhaseEntered(phase)) }

class EndGameTest {
    @Test
    fun `a scripted game to ten ends on the right act with the right winner`() {
        val play = game(seats = 3) {
            STAGE_ONE.forEach {
                reveal(it)
                score(BEN, it)
                score(ANNA, it)
            }
            STAGE_TWO.take(2).forEach {
                reveal(it)
                score(BEN, it)
            }
        }
        assertEquals(9, play.state.points(BEN))
        assertNull(play.state.contender())
        play.addPoints(BEN, "imperial")
        assertEquals(BEN, play.state.contender())

        play.endGame(BEN)
        assertEquals(BEN, play.state.score.winner)
        assertNull(play.state.contender())
        assertEquals("Ben won", summary(game(seats = 3).state, play.log.undoable!!))

        play.undo()
        assertNull(play.state.score.winner)
        play.redo()

        play.reopen()
        assertEquals(BEN, play.state.contender())
    }

    @Test
    fun `whoever arrived first wins over the earlier in initiative`() {
        val play = game(seats = 4, speaker = CLEO) {
            points(BEN, 10)
            points(CLEO, 10)
        }
        assertEquals(BEN, play.state.contender())
    }

    @Test
    fun `in one status phase initiative decides, whoever is tapped first`() {
        val play = game(seats = 3) {
            points(ANNA, 9)
            points(BEN, 9)
            act { listOf(PhaseEntered(Phase.Status)) }
            points(BEN, 1)
            points(ANNA, 1)
        }
        assertEquals(ANNA, play.state.contender())
    }

    @Test
    fun `arrival counts from the grant after which the seat stayed at the target`() {
        val play = game(seats = 3) {
            points(ANNA, 10)
            points(BEN, 10)
            points(ANNA, -1)
            points(ANNA, 1)
        }
        assertEquals(BEN, play.state.contender())
    }

    @Test
    fun `simultaneous arrival resolves clockwise from the speaker without cards`() {
        val play = game(seats = 4, speaker = CLEO) { act { tenEach(listOf(ANNA, BEN, DAN)) } }
        assertEquals(DAN, play.state.contender())
    }

    @Test
    fun `simultaneous arrival in the agenda phase resolves in speaker order`() {
        val play = game(seats = 4, speaker = DAN) {
            enter(Phase.Agenda)
            act { tenEach(listOf(BEN, CLEO)) }
        }
        assertEquals(BEN, play.state.contender())
    }

    @Test
    fun `the deck running out ends the game`() {
        val play = game(seats = 4, speaker = CLEO) {
            (STAGE_ONE + STAGE_TWO.take(4)).forEach { reveal(it) }
            points(BEN, 3)
            points(DAN, 3)
        }
        assertFalse(play.state.deckSpent())
        play.reveal(STAGE_TWO.last())
        assertTrue(play.state.deckSpent())
        assertNull(play.state.contender())
        assertEquals(DAN, play.state.leader())
        play.endGame(play.state.leader())
        assertEquals(DAN, play.state.score.winner)
    }

    @Test
    fun `a minus taken back leaves the arrival where it was`() {
        val play = game(seats = 3) {
            points(BEN, 10)
            points(ANNA, 10)
            addPoints(BEN, "mutiny", -1)
        }
        assertEquals(ANNA, play.state.contender())
        play.lose(play.state.ledger(BEN).last().id)
        assertEquals(BEN, play.state.contender())
    }

    @Test
    fun `arrival counts from the target as it is now`() {
        val play = game(seats = 3, ruleset = BASE_GAME.copy(vpTarget = 14)) {
            points(BEN, 13)
            points(CLEO, 13)
        }
        assertNull(play.state.contender())
        play.addPoints(CLEO, "sftt")
        play.addPoints(BEN, "imperial")
        assertEquals(CLEO, play.state.contender())
        play.transfer(play.state.ledger(CLEO).last().id, ANNA)
        assertEquals(BEN, play.state.contender())
        play.undo()
        assertEquals(CLEO, play.state.contender())
        play.act { listOf(RulesetEdited(BASE_GAME)) }
        assertEquals(10, play.state.points(BEN))
        assertEquals(BEN, play.state.contender())
    }
}
