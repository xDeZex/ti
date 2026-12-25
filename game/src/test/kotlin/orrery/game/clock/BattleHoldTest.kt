package orrery.game.clock

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import orrery.game.event.ClockPaused
import orrery.game.event.ClockResumed
import orrery.game.log.summary
import orrery.game.round.Phase
import orrery.game.round.endTurn
import orrery.testkit.ANNA
import orrery.testkit.Script
import orrery.testkit.game

private const val START = 1_000_000L

/** A game of three with the timer on since [START], when Anna's turn begins. */
private fun timed(): Script = game(seats = 3, startIn = Phase.Action).apply {
    now = START
    act { setTimer(TimerRules.Default) }
}

private fun Script.at(millis: Long) = apply { now = START + millis }

private fun Script.hold(millis: Long) = at(millis).act { holdForBattle() }

private fun Script.release(millis: Long) = at(millis).act { releaseFromBattle() }

private fun Script.left(millis: Long) = assertNotNull(state.countdown(START + millis)).left

private fun Script.undoOne(millis: Long) = at(millis).undo(log.undoSteps)

class BattleHoldTest {
    @Test
    fun `the clock stands from the battle's start to its end`() {
        val play = timed()
        play.hold(MINUTE)
        assertTrue(play.state.pausedForBattle)
        assertEquals(4 * MINUTE, play.left(9 * MINUTE))
        play.release(9 * MINUTE)
        assertFalse(play.state.clock.paused)
        assertEquals(3 * MINUTE, play.left(10 * MINUTE))
    }

    @Test
    fun `it is written with events that every version reads`() {
        val play = timed()
        play.hold(MINUTE)
        assertEquals(listOf(ClockPaused, ClockPaused), play.log.liveActs.last().events)
        assertEquals("Paused for the battle", summary(play.state, play.log.liveActs.last()))
        play.release(2 * MINUTE)
        assertEquals(listOf(ClockResumed, ClockResumed), play.log.liveActs.last().events)
    }

    @Test
    fun `a pause somebody made is neither the battle's nor ended with it`() {
        val play = timed()
        play.at(MINUTE).act { pauseClock() }
        play.hold(2 * MINUTE)
        assertFalse(play.state.pausedForBattle)
        play.release(3 * MINUTE)
        assertTrue(play.state.clock.paused)
    }

    @Test
    fun `playing on ends the pause of a forgotten battle, and undo brings it back`() {
        val play = timed()
        play.hold(MINUTE)
        play.at(60 * MINUTE).act { endTurn() }
        assertFalse(play.state.clock.paused)
        assertEquals(emptyList(), play.state.releaseFromBattle())
        play.undoOne(61 * MINUTE)
        assertTrue(play.state.pausedForBattle)
    }

    @Test
    fun `one undo goes past a battle that has ended, to what was done before it`() {
        val play = timed()
        play.at(MINUTE).act { endTurn() }
        play.hold(2 * MINUTE)
        play.release(5 * MINUTE)
        play.hold(6 * MINUTE)
        play.release(8 * MINUTE)
        assertEquals(5, play.log.undoSteps)
        assertEquals("Anna ended turn", summary(play.state, assertNotNull(play.log.undoable)))
        play.undoOne(8 * MINUTE)
        assertEquals(ANNA, assertNotNull(play.state.countdown(START + 8 * MINUTE)).decision.seat)
        assertFalse(play.state.clock.paused)
    }

    @Test
    fun `without a timer there is nothing to stop`() {
        val play = game(seats = 3, startIn = Phase.Action)
        assertEquals(emptyList(), play.state.holdForBattle())
        assertNull(play.log.redoable)
    }
}
