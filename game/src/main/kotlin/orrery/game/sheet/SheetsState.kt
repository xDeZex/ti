package orrery.game.sheet

import orrery.catalog.Ruleset
import orrery.game.event.SheetEvent
import orrery.game.log.Advice
import orrery.game.log.GameState

data object SheetsState

internal fun reduce(state: GameState, event: SheetEvent, at: Long): SheetsState = state.sheets

internal fun advise(state: GameState, ruleset: Ruleset, event: SheetEvent): List<Advice> = emptyList()

internal fun summarize(state: GameState, event: SheetEvent): String = ""
