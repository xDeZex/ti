package orrery.game.log

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import orrery.game.clock.leaveOutAway
import orrery.game.clock.pauseClock
import orrery.game.clock.resumeClock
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
    fun `acts of the clock alone keep the chance to redo`() {
        val play = game(seats = 3) {
            endTurn()
            points(BEN, 1)
            undo(2)
            act { pauseClock() }
            act { resumeClock() }
            now += 60_000
            act { leaveOutAway(60_000, clock.lastAt) }
        }
        assertTrue(play.log.canRedo)
        play.redo()
        play.redo()
        assertEquals(BEN, play.state.activeSeat())
        assertEquals(1, play.state.points(BEN))
        assertFalse(play.log.canRedo)
    }

    @Test
    fun `redo brings back in as many steps what undo took, pauses in between too`() {
        val play = game(seats = 3) {
            endTurn()
            act { pauseClock() }
            act { resumeClock() }
            points(BEN, 1)
        }
        val before = play.log.liveActs
        repeat(2) { play.tapUndo() }
        assertEquals(before.take(1), play.log.liveActs)
        play.tapRedo()
        assertEquals(before.dropLast(1), play.log.liveActs)
        assertEquals(before.last(), play.log.redoable)
        play.tapRedo()
        assertEquals(before, play.log.liveActs)
        assertFalse(play.log.canRedo)
    }

    @Test
    fun `redo passes over a pause that older versions left to it`() {
        val play = game(seats = 3) {
            endTurn()
            act { pauseClock() }
            act { resumeClock() }
            points(BEN, 1)
        }
        val before = play.log.liveActs
        play.undo(4)
        play.redo()
        assertEquals(before.last(), play.log.redoable)
        play.tapRedo()
        assertEquals(before, play.log.liveActs)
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
        assertEquals(listOf("Game started, Action phase", "Anna ended turn", "Ben +1 VP"), (0..2).map(::said))
    }

    @Test
    fun `one rewind is as many single undos, and redo walks back an act at a time`() {
        val play = game(seats = 3) {
            endTurn()
            points(BEN, 1)
            pass()
        }
        val acts = play.log.liveActs
        val rewound = GameLog(play.log.records + Undo(0, acts = 2))
        val stepped = GameLog(play.log.records + Undo(0) + Undo(0))
        assertEquals(acts.take(2), rewound.liveActs)
        assertEquals(acts[2], rewound.redoable)
        assertEquals(stepped.liveActs, rewound.liveActs)
        assertEquals(acts.take(3), (rewound + Redo(0)).liveActs)
        assertEquals(acts, (rewound + Redo(0) + Redo(0)).liveActs)
    }

    @Test
    fun `a rewind stops at the first act, and a count that makes no sense withdraws nothing`() {
        val log = game(seats = 3) {
            endTurn()
            pass()
        }.log
        assertEquals(log.liveActs.take(1), (log + Undo(0, acts = Int.MAX_VALUE)).liveActs)
        for (acts in listOf(0, -1, Int.MIN_VALUE)) {
            assertEquals(log.liveActs, (log + Undo(0, acts)).liveActs)
            assertFalse((log + Undo(0, acts)).canRedo)
        }
    }

    @Test
    fun `without acts there is a state too`() {
        assertEquals(null, fold(CATALOG, emptyList()).activeSeat())
    }
}
