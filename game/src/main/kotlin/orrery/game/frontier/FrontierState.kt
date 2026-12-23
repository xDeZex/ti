package orrery.game.frontier

import orrery.catalog.Ruleset
import orrery.game.event.FrontierEvent
import orrery.game.log.Advice
import orrery.game.log.GameState

/** Empty until its package fills it; [placeholder] only makes this a data class. */
data class FrontierState(val placeholder: Unit = Unit)

internal fun reduce(state: GameState, event: FrontierEvent, at: Long): FrontierState = state.frontier

internal fun advise(state: GameState, ruleset: Ruleset, event: FrontierEvent): List<Advice> = emptyList()

internal fun summarize(state: GameState, event: FrontierEvent): String = ""
