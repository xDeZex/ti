package orrery.game.score

import kotlin.test.Test
import kotlin.test.assertEquals
import orrery.catalog.Objective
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
        assertEquals(WinnerChoices(listOf(BEN), deckSpent = true), play.state.winnerChoices())
        // Left without ending: the way to end stays.
        play.agendaPhase()
        assertEquals(WinnerChoices(listOf(BEN), deckSpent = true), play.state.winnerChoices())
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
