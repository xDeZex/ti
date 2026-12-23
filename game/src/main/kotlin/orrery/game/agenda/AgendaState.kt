package orrery.game.agenda

import orrery.catalog.Ruleset
import orrery.game.event.AgendaEvent
import orrery.game.log.Advice
import orrery.game.log.GameState

data object AgendaState

internal fun reduce(state: GameState, event: AgendaEvent, at: Long): AgendaState = state.agenda

internal fun advise(state: GameState, ruleset: Ruleset, event: AgendaEvent): List<Advice> = emptyList()

internal fun summarize(state: GameState, event: AgendaEvent): String = ""
