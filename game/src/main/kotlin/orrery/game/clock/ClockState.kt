package orrery.game.clock

import kotlin.math.abs
import orrery.game.SeatId
import orrery.game.event.BankChanged
import orrery.game.event.BanksToppedUp
import orrery.game.event.ClockEvent
import orrery.game.event.ClockPaused
import orrery.game.event.ClockResumed
import orrery.game.event.DecisionRestarted
import orrery.game.event.TimeAway
import orrery.game.event.TimerSet
import orrery.game.log.Act
import orrery.game.log.Advice
import orrery.game.log.GameState
import orrery.game.round.Phase
import orrery.game.score.isOver
import orrery.game.setup.isPlaying
import orrery.game.setup.nameOf
import orrery.game.setup.seatsPlaying

/**
 * All times in milliseconds, pauses left out.
 *
 * @property seats how long each seat has had the move, up to [lastAt]
 * @property phases how long each phase has taken, over all rounds, up to [lastAt]
 * @property roundPhases the same for each round by itself
 * @property lastAt when the latest act was done; null before the first
 * @property latest what the latest act added, so that [TimeAway] can take it off again
 * @property forBattle the pause there is was made for a battle; means nothing while not [paused]
 * @property breaks what does not count although no live act says so
 * @property timer the turn timer; [seats] and [phases] know nothing of it
 * @property since the time of the latest record, an undo or redo included; [timer] is kept up to it
 */
data class ClockState(
    val seats: Map<SeatId, Long> = emptyMap(),
    val phases: Map<Phase, Long> = emptyMap(),
    val roundPhases: Map<Pair<Int, Phase>, Long> = emptyMap(),
    val lastAt: Long? = null,
    val paused: Boolean = false,
    val forBattle: Boolean = false,
    val latest: Interval? = null,
    val breaks: List<Break> = emptyList(),
    val timer: TimerState = TimerState(),
    val since: Long? = null,
)

/** Time counted for [phase] of [round], and for [seat] when one had the move. */
data class Interval(val millis: Long, val round: Int, val phase: Phase, val seat: SeatId?)

/**
 * The clock as [act] finds it, before any of its events: the time since the act before has gone to whoever had the
 * move then. An act that plays on ends a pause; the paused time stays uncounted.
 */
internal fun takeIn(state: GameState, act: Act): ClockState {
    val millis = state.runningFor(act.at)
    val latest = if (millis > 0) Interval(millis, state.round.number, state.round.phase, state.onTheMove()) else null
    val playsOn = !state.isOver() && act.playsOn
    val decision = if (state.clock.timer.rules == null) null else state.deciding()
    val clock = state.clock.copy(
        lastAt = act.at,
        since = act.at,
        paused = state.clock.paused && !playsOn,
        forBattle = act.pausesForBattle(state.clock.paused && !playsOn, state.clock.forBattle),
        latest = latest,
        timer = state.clock.timer.taking(decision, state.timerRuns(act.at)),
    )
    return if (latest == null) clock else clock.add(latest)
}

internal fun reduce(state: GameState, event: ClockEvent, at: Long): ClockState {
    val clock = state.clock
    // A game that is over stands still.
    if (state.isOver()) return clock
    return when (event) {
        is ClockPaused -> clock.copy(paused = true)

        is ClockResumed -> clock.copy(paused = false)

        is TimeAway -> if (event.counted) clock else clock.leaveOut(event.millis)

        is TimerSet -> clock.timed { playing(event.rules?.sound(), state.setup.seats.map { it.id }) }

        is BankChanged -> clock.timed { giving(listOfNotNull(event.seat.takeIf(state::isPlaying)), event.millis) }

        is BanksToppedUp -> clock.timed { giving(state.seatsPlaying().map { it.id }, event.millis) }

        is DecisionRestarted -> clock.timed {
            state.running()?.takeIf { it.seat == event.seat }?.let(::afresh) ?: this
        }
    }
}

private fun ClockState.timed(change: TimerState.() -> TimerState) = copy(timer = timer.change())

/** Takes up to [millis] of what the latest act added off again. */
private fun ClockState.leaveOut(millis: Long): ClockState {
    val without = timer.without(millis)
    val added = latest ?: return copy(timer = without)
    val off = millis.coerceIn(0, added.millis)
    return add(added.copy(millis = -off)).copy(latest = added.copy(millis = added.millis - off), timer = without)
}

private fun ClockState.add(time: Interval): ClockState = copy(
    phases = phases.add(time.phase, time.millis),
    roundPhases = roundPhases.add(time.round to time.phase, time.millis),
    seats = if (time.seat == null) seats else seats.add(time.seat, time.millis),
)

/** A clock back at nothing is no entry, as if it had never run. */
private fun <K> Map<K, Long>.add(key: K, millis: Long): Map<K, Long> {
    val sum = (this[key] ?: 0) + millis
    return if (sum == 0L) this - key else this + (key to sum)
}

internal fun advise(state: GameState, event: ClockEvent): List<Advice> = emptyList()

internal fun summarize(state: GameState, event: ClockEvent): String = when (event) {
    is ClockPaused -> "Paused"
    is ClockResumed -> "Resumed"
    is TimeAway -> if (event.counted) "Counted ${minutes(event)} min away" else "Left out ${minutes(event)} min"
    is TimerSet -> event.rules?.let { "Timer: ${spell(it.turn)} a turn, bank ${spell(it.bank)}" } ?: "Timer off"
    is BankChanged -> "${state.nameOf(event.seat)}'s bank ${if (event.millis < 0) "−" else "+"}${spell(event.millis)}"
    is BanksToppedUp -> "Every bank +${spell(event.millis)}"
    is DecisionRestarted -> "${event.seat?.let(state::nameOf) ?: "The table"}'s clock started again"
}

private fun minutes(away: TimeAway): Long = away.millis.coerceAtLeast(0) / 60_000

/** "4:05"; without a sign. */
private fun spell(millis: Long): String = abs(millis / 1_000).let { "${it / 60}:${"%02d".format(it % 60)}" }
