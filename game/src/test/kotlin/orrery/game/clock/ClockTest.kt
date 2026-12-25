package orrery.game.clock

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import orrery.catalog.FactionId
import orrery.game.event.ClockPaused
import orrery.game.event.ClockResumed
import orrery.game.event.GameEvent
import orrery.game.event.TimeAway
import orrery.game.log.Act
import orrery.game.log.Command
import orrery.game.log.fold
import orrery.game.log.summary
import orrery.game.round.Phase
import orrery.game.round.endTurn
import orrery.game.round.pass
import orrery.game.score.adjustPoints
import orrery.game.score.endGame
import orrery.game.score.reopenGame
import orrery.game.setup.setFaction
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.CATALOG
import orrery.testkit.CLEO
import orrery.testkit.Script
import orrery.testkit.game
import orrery.testkit.randomGame

/** When the scripts create their game; times in the tests count from here. */
private const val START = 1_000_000L

private fun Script.at(millis: Long, command: Command) {
    now = START + millis
    act(command)
}

private fun Script.seatTimes(millis: Long) = listOf(ANNA, BEN, CLEO).map { state.seatTime(it, START + millis) }

private fun Script.phaseTimes(millis: Long) = Phase.entries.map { state.phaseTime(it, START + millis) }

class ClockTest {
    @Test
    fun `the time goes to the seat on the move and to the phase, also while it still runs`() {
        val play = game(seats = 3)
        play.at(5_000) { endTurn() }
        play.at(12_000) { endTurn() }
        assertEquals(listOf(5_000L, 7_000L, 0L), play.seatTimes(12_000))
        assertEquals(listOf(5_000L, 7_000L, 3_000L), play.seatTimes(15_000))
        assertEquals(listOf(0L, 15_000L, 0L, 0L), play.phaseTimes(15_000))
        assertEquals(CLEO, play.state.onTheMove())
        assertEquals(3_000L, play.state.timeSinceLastAct(START + 15_000))
    }

    @Test
    fun `paused time is left out`() {
        val play = game(seats = 3)
        play.at(4_000) { pauseClock() }
        assertTrue(play.state.clock.paused)
        assertEquals(listOf(4_000L, 0L, 0L), play.seatTimes(60_000))
        assertEquals(0L, play.state.timeSinceLastAct(START + 60_000))
        play.at(100_000) { resumeClock() }
        play.at(103_000) { endTurn() }
        assertEquals(listOf(7_000L, 0L, 0L), play.seatTimes(103_000))
        assertEquals(listOf(0L, 7_000L, 0L, 0L), play.phaseTimes(103_000))
    }

    @Test
    fun `playing on ends a pause, other taps do not`() {
        val play = game(seats = 3)
        play.at(1_000) { pauseClock() }
        play.at(20_000) { adjustPoints(BEN, 1) }
        assertTrue(play.state.clock.paused)
        play.at(50_000) { endTurn() }
        assertFalse(play.state.clock.paused)
        assertEquals(listOf(1_000L, 2_000L, 0L), play.seatTimes(52_000))
    }

    @Test
    fun `a correction that leaves the turn where it is does not end a pause`() {
        val play = game(seats = 3, startIn = Phase.Strategy) {
            pick(1, 2, 3, 4, 5, 6)
            startActionPhase()
            act { pauseClock() }
            act { setFaction(CLEO, FactionId("naalu")) }
        }
        assertEquals(ANNA, play.state.onTheMove())
        assertTrue(play.state.clock.paused)
    }

    @Test
    fun `a rewind past a pause leaves the break uncounted, and redo restores the same times`() {
        val play = game(seats = 3)
        play.at(2_000) { pauseClock() }
        play.at(10_000) { resumeClock() }
        play.at(13_000) { endTurn() }
        val paused = play.state
        assertEquals(mapOf(ANNA to 5_000L), paused.clock.seats)
        play.undo(3)
        assertEquals(listOf(6_000L, 0L, 0L), play.seatTimes(14_000))
        assertEquals(6_000L, play.state.phaseTime(Phase.Action, START + 14_000))
        repeat(3) { play.redo() }
        assertEquals(paused, play.state)
    }

    @Test
    fun `a pause taken back was a break until then`() {
        val play = game(seats = 3)
        play.at(2_000) { pauseClock() }
        play.now = START + 30_000
        play.undo()
        assertFalse(play.state.clock.paused)
        assertEquals(listOf(3_000L, 0L, 0L), play.seatTimes(31_000))
        play.at(32_000) { endTurn() }
        assertEquals(listOf(4_000L, 1_000L, 0L), play.seatTimes(33_000))
    }

    @Test
    fun `time left out stays out after a rewind past it, but undoing just that counts it`() {
        val play = game(seats = 3)
        play.at(1_000) { adjustPoints(BEN, 1) }
        play.at(601_000) { leaveOutAway(600_000, clock.lastAt) }
        play.undo()
        assertEquals(listOf(605_000L, 0L, 0L), play.seatTimes(605_000))
        play.redo()
        play.at(605_000) { endTurn() }
        play.undo(2)
        assertEquals(listOf(6_000L, 0L, 0L), play.seatTimes(606_000))
    }

    @Test
    fun `undoing time left out counts it, though a pause since goes along`() {
        fun play() = game(seats = 3).also { play ->
            play.at(1_000) { adjustPoints(BEN, 1) }
            play.at(601_000) { leaveOutAway(600_000, clock.lastAt) }
            play.at(602_000) { pauseClock() }
        }

        val ended = play()
        ended.at(611_000) { resumeClock() }
        ended.tapUndo()
        assertEquals(listOf(602_000L, 0L, 0L), ended.seatTimes(611_000))
        ended.tapRedo()
        assertEquals(listOf(2_000L, 0L, 0L), ended.seatTimes(611_000))

        val open = play()
        open.now = START + 611_000
        repeat(2) { open.tapUndo() }
        assertEquals(listOf(602_000L, 0L, 0L), open.seatTimes(611_000))
    }

    @Test
    fun `breaks taken back are kept in order of time, however they were withdrawn`() {
        val play = game(seats = 3)
        play.at(1_000) { pauseClock() }
        play.at(2_000) { resumeClock() }
        play.at(3_000) { pauseClock() }
        play.at(4_000) { resumeClock() }
        play.undo(4)
        assertEquals(listOf(START + 1_000, START + 3_000), play.log.breaks.map { it.from })
    }

    @Test
    fun `an act redone after a pause counts no time twice`() {
        val play = game(seats = 3)
        play.at(5_000) { endTurn() }
        play.undo()
        play.at(10_000) { pauseClock() }
        play.at(20_000) { resumeClock() }
        play.redo()
        assertEquals(BEN, play.state.onTheMove())
        assertEquals(listOf(11_000L, 4_000L, 0L), play.seatTimes(25_000))
        assertEquals(15_000L, play.state.phaseTime(Phase.Action, START + 25_000))
    }

    @Test
    fun `in the strategy phase the clock runs for who is picking`() {
        val play = game(seats = 3, startIn = Phase.Strategy)
        play.now = START + 6_000
        play.pick(1)
        play.now = START + 8_000
        play.pick(2)
        assertEquals(listOf(6_000L, 2_000L, 0L), play.seatTimes(8_000))
        assertEquals(listOf(8_000L, 0L, 0L, 0L), play.phaseTimes(8_000))
    }

    @Test
    fun `in the status phase only the phase has a clock`() {
        val play = game(seats = 3)
        play.at(1_000) { pass() }
        play.at(2_000) { pass() }
        play.at(3_000) { pass() }
        assertNull(play.state.onTheMove())
        play.at(9_000) { adjustPoints(BEN, 1) }
        assertEquals(listOf(1_000L, 1_000L, 1_000L), play.seatTimes(9_000))
        assertEquals(listOf(0L, 3_000L, 6_000L, 0L), play.phaseTimes(9_000))
    }

    @Test
    fun `the clocks stand while the game is over`() {
        val play = game(seats = 3)
        play.at(3_000) { endGame(BEN) }
        assertEquals(listOf(3_000L, 0L, 0L), play.seatTimes(90_000))
        assertEquals(0L, play.state.timeSinceLastAct(START + 90_000))
        assertEquals(emptyList(), play.state.pauseClock())
        assertEquals(emptyList(), play.state.resumeClock())
        assertEquals(emptyList(), play.state.leaveOutAway(1_000, play.state.clock.lastAt))
        play.at(100_000) { reopenGame() }
        assertEquals(listOf(5_000L, 0L, 0L), play.seatTimes(102_000))
        assertEquals(listOf(0L, 5_000L, 0L, 0L), play.phaseTimes(102_000))
    }

    @Test
    fun `time away that is not counted comes off again, the rest stays`() {
        val play = game(seats = 3)
        play.at(1_000) { adjustPoints(BEN, 1) }
        play.at(AWAY_AFTER + 61_000) { leaveOutAway(AWAY_AFTER, clock.lastAt) }
        assertEquals(listOf(61_000L, 0L, 0L), play.seatTimes(AWAY_AFTER + 61_000))
        assertEquals(listOf(0L, 61_000L, 0L, 0L), play.phaseTimes(AWAY_AFTER + 61_000))
        assertEquals(0L, play.state.timeSinceLastAct(START + AWAY_AFTER + 61_000))
    }

    @Test
    fun `time away never takes off more than the act added`() {
        val play = game(seats = 3)
        play.at(5_000) { endTurn() }
        play.at(8_000) { leaveOutAway(AWAY_AFTER, clock.lastAt) }
        assertEquals(mapOf(ANNA to 5_000L), play.state.clock.seats)
        assertEquals(mapOf(Phase.Action to 5_000L), play.state.clock.phases)
        play.at(12_000) { listOf(TimeAway(3_000, false), TimeAway(3_000, false)) }
        assertEquals(mapOf(ANNA to 5_000L), play.state.clock.seats)
        assertEquals(mapOf(Phase.Action to 5_000L), play.state.clock.phases)
    }

    @Test
    fun `time away that counts, and nonsense, change no total`() {
        val play = game(seats = 3)
        play.at(700_000) { listOf(TimeAway(700_000, true)) }
        assertEquals(listOf(700_000L, 0L, 0L), play.seatTimes(700_000))
        play.at(701_000) { listOf(TimeAway(-5_000, false)) }
        assertEquals(listOf(701_000L, 0L, 0L), play.seatTimes(701_000))
        assertEquals(emptyList(), play.state.leaveOutAway(0, play.state.clock.lastAt))
        assertEquals(emptyList(), play.state.leaveOutAway(-1, play.state.clock.lastAt))
    }

    @Test
    fun `a device clock that went back adds nothing`() {
        val play = game(seats = 3)
        play.at(10_000) { endTurn() }
        assertEquals(listOf(10_000L, 0L, 0L), play.seatTimes(4_000))
        assertEquals(0L, play.state.timeSinceLastAct(START + 4_000))
        play.at(4_000) { endTurn() }
        assertEquals(listOf(10_000L, 0L, 0L), play.seatTimes(4_000))
        play.at(6_000) { endTurn() }
        assertEquals(listOf(10_000L, 0L, 2_000L), play.seatTimes(6_000))
    }

    @Test
    fun `the first act only starts the clock`() {
        assertEquals(ClockState(lastAt = START, since = START), game(seats = 3).state.clock)
    }

    @Test
    fun `pause and resume give nothing when there is nothing to do`() {
        val play = game(seats = 3)
        assertEquals(emptyList(), play.state.resumeClock())
        assertEquals(listOf<GameEvent>(ClockPaused), play.state.pauseClock())
        play.act { pauseClock() }
        assertEquals(emptyList(), play.state.pauseClock())
        assertEquals(emptyList(), play.state.leaveOutAway(1_000, play.state.clock.lastAt))
        assertEquals(listOf<GameEvent>(ClockResumed), play.state.resumeClock())
    }

    @Test
    fun `clock acts in words`() {
        val state = game(seats = 3).state
        val words = listOf(ClockPaused, ClockResumed, TimeAway(725_000, false), TimeAway(725_000, true))
            .map { summary(state, Act(START, listOf(it))) }
        assertEquals(listOf("Paused", "Resumed", "Left out 12 min", "Counted 12 min away"), words)
    }

    @Test
    fun `no clock of a random game is below zero, and no seat has more than its phases`() {
        (1..200).forEach { seed ->
            val clock = fold(CATALOG, randomGame(seed).log.liveActs).clock
            assertTrue((clock.seats.values + clock.phases.values).all { it > 0 })
            assertTrue(clock.seats.values.sum() <= clock.phases.values.sum())
        }
    }
}
