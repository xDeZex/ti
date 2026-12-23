package orrery.game.round

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import orrery.game.score.unrevealed
import orrery.testkit.game

class TurnUpTest {
    @Test
    fun `one act turns the card up and finishes the step`() {
        val play = game(seats = 3) { repeat(3) { pass() } }
        val card = play.state.unrevealed().first().id

        play.act { turnUp(card) }
        assertEquals(listOf(card), play.state.score.revealed.toList())
        assertFalse(StatusStep.RevealObjective in play.state.stepsToDo())

        play.undo()
        assertEquals(emptyList(), play.state.score.revealed.toList())
        assertEquals(true, StatusStep.RevealObjective in play.state.stepsToDo())
    }

    @Test
    fun `nothing for a card that is face up already`() {
        val play = game(seats = 3) { repeat(3) { pass() } }
        val card = play.state.unrevealed().first().id
        play.reveal(card)
        assertEquals(emptyList(), play.state.turnUp(card))
    }
}
