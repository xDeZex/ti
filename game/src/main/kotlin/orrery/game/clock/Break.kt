package orrery.game.clock

import orrery.game.event.ClockEvent
import orrery.game.event.ClockPaused
import orrery.game.event.ClockResumed
import orrery.game.event.GameEvent
import orrery.game.event.RoundEvent
import orrery.game.event.TimeAway
import orrery.game.event.TimerSet
import orrery.game.event.TurnKept
import orrery.game.log.Act

/** Time the table did not play, which stays uncounted when the act that says so is withdrawn. */
data class Break(val from: Long, val until: Long)

/** The breaks inside [from] to [until], in milliseconds; where they overlap, once. In order of [Break.from]. */
internal fun List<Break>.within(from: Long, until: Long): Long {
    var reached = from
    return sumOf { pause ->
        val start = maxOf(pause.from, reached)
        val end = minOf(pause.until, until)
        reached = maxOf(reached, end)
        (end - start).coerceAtLeast(0)
    }
}

/** Only about the clocks, so it changes nothing in the game itself. */
internal val Act.isClockOnly: Boolean get() = events.all { it is ClockEvent }

/** The game is played on, which also ends a pause. */
internal val Act.playsOn: Boolean get() = events.any { it is RoundEvent && it !is TurnKept }

/** The game has a turn timer from here on, or had one and gives it up. */
internal val Act.setsTimer: Boolean get() = events.any { it is TimerSet }

/** The pause this act began: until one of the acts [after] it ended it, or else until [now]. */
internal fun Act.pause(after: List<Act>, now: Long): Break? = if (ClockPaused in events) {
    Break(at, after.firstOrNull { it.playsOn || ClockResumed in it.events }?.at ?: now)
} else {
    null
}

/** The time away this act left out; it ended with the act. */
internal fun Act.leftOut(): List<Break> = events.leftOutTimes().map { Break(at - it.millis, at) }

internal fun List<GameEvent>.leftOutMillis(): Long = leftOutTimes().sumOf { it.millis }

private fun List<GameEvent>.leftOutTimes() = filterIsInstance<TimeAway>().filter { !it.counted && it.millis > 0 }
