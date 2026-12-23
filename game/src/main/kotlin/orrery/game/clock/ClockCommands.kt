package orrery.game.clock

import orrery.game.event.ClockPaused
import orrery.game.event.ClockResumed
import orrery.game.event.GameEvent
import orrery.game.event.TimeAway
import orrery.game.log.GameState
import orrery.game.score.isOver

// Every command gives nothing where it makes no sense: on a repeated tap, and once the game is over.

fun GameState.pauseClock(): List<GameEvent> = if (clock.paused || isOver()) emptyList() else listOf(ClockPaused)

fun GameState.resumeClock(): List<GameEvent> = if (!clock.paused || isOver()) emptyList() else listOf(ClockResumed)

/**
 * "Leave it out", for [millis] without a tap, as asked when [askedAt] was the time of the latest act. It must be the
 * next act after the gap: any other act counts the gap for good, so a question that is out of date leaves nothing out.
 * Counting it needs no act, the clocks do that anyway.
 */
fun GameState.leaveOutAway(millis: Long, askedAt: Long?): List<GameEvent> =
    if (millis <= 0 || askedAt != clock.lastAt || clock.paused || isOver()) {
        emptyList()
    } else {
        listOf(TimeAway(millis, counted = false))
    }
