package orrery.game.clock

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import orrery.game.event.PhaseEntered
import orrery.game.round.Phase
import orrery.testkit.Script
import orrery.testkit.agendaPhase
import orrery.testkit.game
import orrery.testkit.openAgenda

private const val START = 1_000_000L
private const val SECOND = 1_000L

/** Five minutes a turn, ten in the bank. */
private fun timed(rules: TimerRules = TimerRules.Default, startIn: Phase = Phase.Action): Script =
    game(seats = 3, startIn = startIn).apply {
        now = START
        act { setTimer(rules) }
    }

/** The signal for what passed between two moments after [START]. */
private fun Script.signal(from: Long, to: Long): TimerSignal? =
    state.timerSignal(state.countdown(START + from), state.countdown(START + to))

class TimerSignalTest {
    @Test
    fun `half a minute before the end of the allowance, once`() {
        val play = timed()
        val at = 4 * MINUTE + 30 * SECOND
        assertNull(play.signal(0, at - 1))
        assertEquals(TimerSignal.Nearly, play.signal(at - 1, at))
        assertNull(play.signal(at, at + SECOND))
    }

    @Test
    fun `an allowance of a minute or less warns ten seconds before its end`() {
        val play = timed(TimerRules.Default.copy(turn = MINUTE))
        assertNull(play.signal(0, 49 * SECOND))
        assertEquals(TimerSignal.Nearly, play.signal(49 * SECOND, 50 * SECOND))
    }

    @Test
    fun `the end of the allowance, a minute of bank and an empty bank`() {
        val play = timed()
        assertEquals(TimerSignal.Over, play.signal(5 * MINUTE - 1, 5 * MINUTE))
        assertEquals(TimerSignal.BankLow, play.signal(14 * MINUTE - 1, 14 * MINUTE))
        assertEquals(TimerSignal.BankEmpty, play.signal(15 * MINUTE - 1, 15 * MINUTE))
        assertNull(play.signal(15 * MINUTE, 30 * MINUTE))
    }

    @Test
    fun `much passed at once makes the strongest signal only`() {
        assertEquals(TimerSignal.BankEmpty, timed().signal(0, 30 * MINUTE))
        assertEquals(TimerSignal.BankLow, timed().signal(0, 14 * MINUTE))
    }

    @Test
    fun `a bank of a minute or less is not called low`() {
        val play = timed(TimerRules.Default.copy(bank = MINUTE))
        assertEquals(TimerSignal.Over, play.signal(5 * MINUTE - 1, 5 * MINUTE))
        assertNull(play.signal(5 * MINUTE, 5 * MINUTE + SECOND))
    }

    @Test
    fun `without a bank the end of the allowance is the end of the time`() {
        val play = timed(TimerRules.Default.copy(bank = 0))
        assertEquals(TimerSignal.Over, play.signal(5 * MINUTE - 1, 5 * MINUTE))
        assertNull(play.signal(5 * MINUTE, 20 * MINUTE))
    }

    @Test
    fun `the table's clock warns and ends`() {
        val play = timed().apply { act { listOf(PhaseEntered(Phase.Status)) } }
        assertNull(play.state.countdown(START)?.decision?.seat)
        // The stage began with the record before the latest second.
        val began = play.now - START - SECOND
        val warned = began + 4 * MINUTE + 30 * SECOND
        assertEquals(TimerSignal.Nearly, play.signal(warned - 1, warned))
        assertEquals(TimerSignal.Over, play.signal(warned, began + 5 * MINUTE))
    }

    @Test
    fun `the talk on an agenda is a clock of the table`() {
        val play = timed().apply {
            agendaPhase()
            openAgenda()
        }
        // The talk began with the agenda, the record before the latest second.
        val over = play.now - START - SECOND + 5 * MINUTE
        assertEquals(TimerSignal.Over, play.signal(over - 1, over))
        assertNull(play.signal(over, over + 20 * MINUTE))
    }

    @Test
    fun `following a strategy card is a clock of the table`() {
        val play = game(seats = 4, startIn = Phase.Strategy) {
            pick(1, 2, 3, 4, 5, 6, 7, 8)
            startActionPhase()
            now = START
            act { setTimer(TimerRules.Default) }
            now = START
            play(1)
        }
        assertNull(play.state.countdown(START)?.decision?.seat)
        assertEquals(TimerSignal.Over, play.signal(2 * MINUTE - 1, 2 * MINUTE))
        assertNull(play.signal(2 * MINUTE, 20 * MINUTE))
    }

    @Test
    fun `nothing without a timer`() {
        val play = game(seats = 3)
        assertNull(play.state.timerSignal(null, play.state.countdown(play.now + 60 * MINUTE)))
    }
}
