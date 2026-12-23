package orrery.game.score

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import orrery.catalog.ObjectiveId
import orrery.game.log.summary
import orrery.testkit.BEN
import orrery.testkit.game

private val CORNER = ObjectiveId("corner")

class ObjectivesTest {
    @Test
    fun `a revealed objective is scored and the standings follow`() {
        val play = game(seats = 3) {
            reveal(CORNER)
            score(BEN, CORNER)
        }
        assertEquals(listOf("Corner the Market"), play.state.revealedObjectives().map { it.name })
        assertTrue(play.state.hasScored(BEN, CORNER))
        assertEquals(BEN, play.state.standings().first().seat.id)
        assertEquals(1, play.state.points(BEN))
    }

    @Test
    fun `undo takes a score back and then the reveal`() {
        val play = game(seats = 3) {
            reveal(CORNER)
            score(BEN, CORNER)
        }
        assertEquals("Ben scored Corner the Market", summary(game(seats = 3).state, play.log.undoable!!))
        play.undo()
        assertFalse(play.state.hasScored(BEN, CORNER))
        assertEquals(0, play.state.points(BEN))
        play.undo()
        assertEquals(emptyList(), play.state.score.revealed)
    }

    @Test
    fun `a second tap takes the score back`() {
        val play = game(seats = 3) {
            reveal(CORNER)
            score(BEN, CORNER)
            score(BEN, CORNER)
        }
        assertEquals(0, play.state.points(BEN))
    }

    @Test
    fun `nothing is revealed twice`() {
        val play = game(seats = 3) {
            reveal(CORNER)
            reveal(CORNER)
        }
        assertEquals(listOf(CORNER), play.state.score.revealed)
        assertEquals(2, play.log.records.size)
    }
}
