package orrery.game.log

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import orrery.game.round.activeSeat
import orrery.game.score.points
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.CATALOG
import orrery.testkit.game

class GameLogTest {
    @Test
    fun `undo and redo walk the acts back and forth`() {
        val play = game(seats = 3) {
            endTurn()
            points(BEN, 1)
        }
        val before = play.state
        play.undo()
        assertEquals(0, play.state.points(BEN))
        assertEquals(BEN, play.state.activeSeat())
        play.undo()
        assertEquals(ANNA, play.state.activeSeat())
        play.redo()
        play.redo()
        assertEquals(before, play.state)
        assertEquals(7, play.log.records.size)
    }

    @Test
    fun `a new act ends the chance to redo`() {
        val play = game(seats = 3) {
            endTurn()
            undo()
        }
        assertTrue(play.log.canRedo)
        play.pass()
        assertFalse(play.log.canRedo)
        play.redo()
        assertEquals(setOf(ANNA), play.state.round.passed)
    }

    @Test
    fun `the act that created the game cannot be undone`() {
        val play = game(seats = 3)
        assertFalse(play.log.canUndo)
        play.undo()
        assertEquals(3, play.state.setup.seats.size)
        assertFalse(play.log.canRedo)
    }

    @Test
    fun `an act is summed up in the state it was done in`() {
        val play = game(seats = 3) {
            endTurn()
            points(BEN, 1)
        }
        fun said(index: Int) = summary(fold(CATALOG, play.log.liveActs.take(index)), play.log.liveActs[index])
        assertEquals(listOf("Game started", "Anna ended turn", "Ben +1 VP"), (0..2).map(::said))
    }

    @Test
    fun `without acts there is a state too`() {
        assertEquals(null, fold(CATALOG, emptyList()).activeSeat())
    }
}
