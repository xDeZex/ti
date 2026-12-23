package orrery.game.frontier

import orrery.catalog.Ruleset
import orrery.game.event.FrontierEvent
import orrery.game.log.Advice
import orrery.game.log.GameState

data object FrontierState

internal fun reduce(state: GameState, event: FrontierEvent, at: Long): FrontierState = state.frontier

internal fun advise(state: GameState, ruleset: Ruleset, event: FrontierEvent): List<Advice> = emptyList()

internal fun summarize(state: GameState, event: FrontierEvent): String = ""
