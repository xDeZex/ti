package orrery.game.clock

import orrery.game.SeatId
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

/** How long nobody has tapped anything; 0 while paused or over. */
fun GameState.timeSinceLastAct(now: Long): Long = runningFor(now)

/** What the running clocks have not taken in yet, breaks left out. A device clock that went back gives nothing. */
internal fun GameState.runningFor(now: Long): Long {
    val since = clock.lastAt
    if (since == null || clock.paused || isOver()) return 0
    return (now - since - clock.breaks.within(since, now)).coerceAtLeast(0)
}
