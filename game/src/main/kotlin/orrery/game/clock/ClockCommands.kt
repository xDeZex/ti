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
 * Answers "count the time away?" for [millis] without a tap. It must be the next act after the gap: any other act
 * counts the gap for good.
 */
fun GameState.answerAway(millis: Long, count: Boolean): List<GameEvent> =
    if (millis <= 0 || clock.paused || isOver()) emptyList() else listOf(TimeAway(millis, count))
