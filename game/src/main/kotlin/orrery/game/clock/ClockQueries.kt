package orrery.game.clock

import orrery.game.SeatId
import orrery.game.event.TimerSet
import orrery.game.log.GameLog
import orrery.game.log.GameState
import orrery.game.round.Phase
import orrery.game.round.activeSeat
import orrery.game.round.pickingSeat
import orrery.game.score.isOver

/** After this long without an act, the table is asked whether to count the time away. */
const val AWAY_AFTER: Long = 10 * 60_000L

/** Who the clock runs for: the active seat, in the strategy phase the one picking. Null when nobody has the move. */
fun GameState.onTheMove(): SeatId? = activeSeat() ?: pickingSeat()

/** How long [seat] has had the move, the running time up to [now] included. */
fun GameState.seatTime(seat: SeatId, now: Long): Long =
    (clock.seats[seat] ?: 0) + if (seat == onTheMove()) runningFor(now) else 0

/** How long [phase] has taken in all rounds, the running time up to [now] included. */
fun GameState.phaseTime(phase: Phase, now: Long): Long =
    (clock.phases[phase] ?: 0) + if (phase == round.phase) runningFor(now) else 0

/** How long the phase the game is in has taken in this round, the running time up to [now] included. */
fun GameState.thisPhaseTime(now: Long): Long = (clock.roundPhases[round.number to round.phase] ?: 0) + runningFor(now)

/** How long nobody has tapped anything; 0 while paused or over. */
fun GameState.timeSinceLastAct(now: Long): Long = runningFor(now)

/** What the running clocks have not taken in yet, breaks left out. A device clock that went back gives nothing. */
internal fun GameState.runningFor(now: Long): Long {
    val since = clock.lastAt
    if (since == null || clock.paused || isOver()) return 0
    return (now - since - clock.breaks.within(since, now)).coerceAtLeast(0)
}

/** The same for the turn timer, which counts from the latest record of any kind and so needs no breaks. */
internal fun GameState.timerRuns(now: Long): Long {
    val since = clock.since
    if (clock.timer.rules == null || since == null || clock.paused || isOver()) return 0
    return (now - since).coerceAtLeast(0)
}

/** What the timer allowed when it last ran, to switch it on again with; null where the game never had one. */
fun GameLog.lastTimerRules(): TimerRules? = liveActs.asReversed().firstNotNullOfOrNull { act ->
    act.events.filterIsInstance<TimerSet>().firstNotNullOfOrNull { it.rules }
}

/**
 * The running clock of the turn timer.
 *
 * @property allowance what is left of the time for this decision; the [bank] runs once it is used up
 * @property over how long the decision has taken beyond both
 */
data class Countdown(val decision: Decision, val allowance: Long, val bank: Long, val over: Long) {
    /** The clock to show: the allowance while it lasts, then the bank. 0 once both are used up. */
    val left: Long get() = if (allowance > 0) allowance else bank
}

/** What the turn timer counts down at [now]; null without a timer, and where nothing has a clock. */
fun GameState.countdown(now: Long): Countdown? {
    val timer = timerAt(now)
    if (timer.rules == null || isOver()) return null
    return running(timer)?.let {
        Countdown(it, timer.allowanceLeft(it), it.seat?.let(timer.banks::get) ?: 0, timer.spent[it]?.over ?: 0)
    }
}

/** All the time the timer gives for [decision], the bank aside; 0 without a timer. */
fun GameState.allowed(decision: Decision): Long = clock.timer.rules?.allowance(decision) ?: 0

/** What [seat] has left in its bank at [now]. Null while the game has never had a timer. */
fun GameState.bank(seat: SeatId, now: Long): Long? = timerAt(now).banks[seat]

/** What [seat]'s bank was given in this game beyond the rules, less what was taken from it. */
fun GameState.given(seat: SeatId): Long = clock.timer.given[seat] ?: 0

internal fun GameState.timerAt(now: Long): TimerState {
    val millis = timerRuns(now)
    return if (millis == 0L) clock.timer else clock.timer.charged(deciding(), millis)
}

/** The decision whose clock runs. */
internal fun GameState.running(timer: TimerState = clock.timer): Decision? =
    deciding()?.takeIf { it.seat != null || (timer.rules?.allowance(it) ?: 0) > 0 }
