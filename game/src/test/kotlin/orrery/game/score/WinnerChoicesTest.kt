package orrery.game.score

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import orrery.catalog.Objective
import orrery.game.round.StatusStep
import orrery.game.round.finishStep
import orrery.game.round.startActionPhase
import orrery.game.round.stepsToDo
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.Script
import orrery.testkit.agendaPhase
import orrery.testkit.game

class WinnerChoicesTest {
    private fun Script.revealAll() =
        state.unrevealed().filter { it.type == Objective.Type.Public }.take(10).forEach { reveal(it.id) }

    @Test
    fun `nobody while no end has come`() {
        assertEquals(WinnerChoices(emptyList(), deckSpent = false), game(seats = 3).state.winnerChoices())
    }

    @Test
    fun `the seat at the target`() {
        val play = game(seats = 3) { points(BEN, 10) }
        assertEquals(WinnerChoices(listOf(BEN), deckSpent = false), play.state.winnerChoices())
    }

    @Test
    fun `the leader once a card is to be revealed and none is left`() {
        val play = game(seats = 3) {
            points(BEN, 3)
            revealAll()
        }
        assertEquals(WinnerChoices(emptyList(), deckSpent = false), play.state.winnerChoices())
        play.everyonePasses()
        play.act { finishStep(StatusStep.ScoreObjectives) }
        assertEquals(WinnerChoices(listOf(BEN), deckSpent = true), play.state.winnerChoices())
        // Left without ending: the way to end stays.
        play.agendaPhase()
        assertEquals(WinnerChoices(listOf(BEN), deckSpent = true), play.state.winnerChoices())
    }

    @Test
    fun `nobody is offered for a spent deck while the table still scores`() {
        val play = game(seats = 3) {
            revealAll()
            everyonePasses()
            points(BEN, 3)
        }
        assertEquals(WinnerChoices(emptyList(), deckSpent = false), play.state.winnerChoices())
    }

    @Test
    fun `the last card turned up on Score in a status phase ends nothing in that round`() {
        val play = game(seats = 3) {
            state.unrevealed().take(9).forEach { reveal(it.id) }
            everyonePasses()
            act { finishStep(StatusStep.ScoreObjectives) }
            reveal(state.unrevealed().first().id)
        }
        assertTrue(StatusStep.RevealObjective !in play.state.stepsToDo())
        assertEquals(WinnerChoices(emptyList(), deckSpent = false), play.state.winnerChoices())
        play.undo()
        assertTrue(StatusStep.RevealObjective in play.state.stepsToDo())
    }

    /** The card was on the table already, so this round's own reveal is still due, and there is none left for it. */
    @Test
    fun `entering a card that was missing leaves the reveal due`() {
        val play = game(seats = 3) {
            repeat(8) {
                act { startActionPhase() }
                everyonePasses()
                nextRound()
            }
            state.unrevealed().take(9).forEach { reveal(it.id) }
            act { startActionPhase() }
            everyonePasses()
            act { finishStep(StatusStep.ScoreObjectives) }
            reveal(state.unrevealed().first().id)
        }
        assertEquals(9, play.state.round.number)
        assertEquals(true, play.state.winnerChoices().deckSpent)
    }

    @Test
    fun `nobody once a winner is declared`() {
        val play = game(seats = 3) {
            revealAll()
            endGame(ANNA)
        }
        assertEquals(WinnerChoices(emptyList(), deckSpent = false), play.state.winnerChoices())
    }
}
