package orrery.game.clock

import orrery.catalog.Ruleset
import orrery.game.event.ClockEvent
import orrery.game.log.Advice
import orrery.game.log.GameState

/** Empty until its package fills it; [placeholder] only makes this a data class. */
data class ClockState(val placeholder: Unit = Unit)

internal fun reduce(state: GameState, event: ClockEvent, at: Long): ClockState = state.clock

internal fun advise(state: GameState, ruleset: Ruleset, event: ClockEvent): List<Advice> = emptyList()

internal fun summarize(state: GameState, event: ClockEvent): String = ""
