package orrery.game.score

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.game

class WinnerStandsTest {
    private fun won() = game(seats = 3) {
        points(BEN, 10)
        endGame(BEN)
    }

    @Test
    fun `a winner stands until the score falls under them`() {
        val play = won()
        assertTrue(play.state.winnerStands())
        play.points(BEN, -1)
        assertFalse(play.state.winnerStands())
        play.points(BEN, 1)
        assertTrue(play.state.winnerStands())
    }

    @Test
    fun `another who gets to the target later does not unseat the first`() {
        val play = won()
        play.points(ANNA, 10)
        assertTrue(play.state.winnerStands())
        play.points(BEN, -1)
        assertFalse(play.state.winnerStands())
        assertEquals(ANNA, play.state.contenderOnReopening())
    }

    @Test
    fun `with the deck spent the winner stands below the target while nobody has more`() {
        val play = game(seats = 3) {
            points(BEN, 4)
            state.unrevealed().take(10).forEach { reveal(it.id) }
            endGame(BEN)
        }
        assertTrue(play.state.winnerStands())
        play.points(ANNA, 5)
        assertFalse(play.state.winnerStands())
    }

    @Test
    fun `a winner named when time was up stands until somebody gets further ahead`() {
        val play = game(seats = 3) {
            points(BEN, 7)
            points(ANNA, 8)
            act { stopGame(BEN) }
        }
        assertTrue(play.state.winnerStands())
        play.points(BEN, 1)
        assertTrue(play.state.winnerStands())
        play.points(ANNA, 1)
        assertTrue(play.state.winnerStands())
        play.points(ANNA, 1)
        assertFalse(play.state.winnerStands())
    }

    /** Status scoring goes in initiative order, so the earlier seat reaches the target first (LRR 81.1, 98.7). */
    @Test
    fun `in a status phase a named winner is questioned once an earlier seat has the target too`() {
        val play = game(seats = 3) {
            everyonePasses()
            points(BEN, 10)
            endGame(BEN)
            points(ANNA, 10)
        }
        assertFalse(play.state.winnerStands())
    }
}
