package orrery.game.clock

import orrery.catalog.Ruleset
import orrery.game.SeatId
import orrery.game.event.ClockEvent
import orrery.game.event.ClockPaused
import orrery.game.event.ClockResumed
import orrery.game.event.TimeAway
import orrery.game.log.Act
import orrery.game.log.Advice
import orrery.game.log.GameState
import orrery.game.round.Phase
import orrery.game.score.isOver

/**
 * All times in milliseconds, pauses left out.
 *
 * @property seats how long each seat has had the move, up to [lastAt]
 * @property phases how long each phase has taken, over all rounds, up to [lastAt]
 * @property lastAt when the latest act was done; null before the first
 * @property latest what the latest act added, so that [TimeAway] can take it off again
 * @property breaks what does not count although no live act says so
 */
data class ClockState(
    val seats: Map<SeatId, Long> = emptyMap(),
    val phases: Map<Phase, Long> = emptyMap(),
    val lastAt: Long? = null,
    val paused: Boolean = false,
    val latest: Interval? = null,
    val breaks: List<Break> = emptyList(),
)

/** Time counted for [phase], and for [seat] when one had the move. */
data class Interval(val millis: Long, val phase: Phase, val seat: SeatId?)

/**
 * The clock as [act] finds it, before any of its events: the time since the act before has gone to whoever had the
 * move then. An act that plays on ends a pause; the paused time stays uncounted.
 */
internal fun takeIn(state: GameState, act: Act): ClockState {
    val millis = state.runningFor(act.at)
    val latest = if (millis > 0) Interval(millis, state.round.phase, state.onTheMove()) else null
    val playsOn = !state.isOver() && act.playsOn
    val clock = state.clock.copy(lastAt = act.at, paused = state.clock.paused && !playsOn, latest = latest)
    return if (latest == null) clock else clock.add(latest.millis, latest.phase, latest.seat)
}

internal fun reduce(state: GameState, event: ClockEvent, at: Long): ClockState {
    val clock = state.clock
    // A game that is over stands still.
    if (state.isOver()) return clock
    return when (event) {
        is ClockPaused -> clock.copy(paused = true)
        is ClockResumed -> clock.copy(paused = false)
        is TimeAway -> if (event.counted) clock else clock.leaveOut(event.millis)
    }
}

/** Takes up to [millis] of what the latest act added off again. */
private fun ClockState.leaveOut(millis: Long): ClockState {
    val added = latest ?: return this
    val off = millis.coerceIn(0, added.millis)
    return add(-off, added.phase, added.seat).copy(latest = added.copy(millis = added.millis - off))
}

private fun ClockState.add(millis: Long, phase: Phase, seat: SeatId?): ClockState = copy(
    phases = phases.add(phase, millis),
    seats = if (seat == null) seats else seats.add(seat, millis),
)

/** A clock back at nothing is no entry, as if it had never run. */
private fun <K> Map<K, Long>.add(key: K, millis: Long): Map<K, Long> {
    val sum = (this[key] ?: 0) + millis
    return if (sum == 0L) this - key else this + (key to sum)
}

internal fun advise(state: GameState, ruleset: Ruleset, event: ClockEvent): List<Advice> = emptyList()

internal fun summarize(state: GameState, event: ClockEvent): String = when (event) {
    is ClockPaused -> "Paused"
    is ClockResumed -> "Resumed"
    is TimeAway -> if (event.counted) "Counted ${minutes(event)} min away" else "Left out ${minutes(event)} min"
}

private fun minutes(away: TimeAway): Long = away.millis.coerceAtLeast(0) / 60_000
