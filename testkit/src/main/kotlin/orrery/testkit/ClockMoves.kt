package orrery.testkit

import kotlin.random.Random
import kotlin.random.nextLong
import orrery.game.clock.answerAway
import orrery.game.clock.pauseClock
import orrery.game.clock.resumeClock
import orrery.game.event.ClockPaused
import orrery.game.event.ClockResumed
import orrery.game.event.TimeAway

internal val clockMoves = Moves(
    sensible = listOf(
        { pauseClock() },
        { resumeClock() },
        { random -> answerAway(someMillis(random), random.nextBoolean()) },
    ),
    senseless = listOf(
        { listOf(ClockPaused) },
        { listOf(ClockResumed) },
        { random -> listOf(TimeAway(someMillis(random), random.nextBoolean())) },
    ),
)

/** Around what lies between two records of a script; may be nothing or less. */
private fun someMillis(random: Random) = random.nextLong(-1_000L..5_000L)
