package orrery.game.log

import orrery.catalog.Catalog
import orrery.game.agenda.AgendaState
import orrery.game.clock.ClockState
import orrery.game.frontier.FrontierState
import orrery.game.round.RoundState
import orrery.game.score.ScoreState
import orrery.game.setup.SetupState
import orrery.game.sheet.SheetsState

/** Everything the live acts add up to. One slice per event family; what can be derived is a query, not a field. */
data class GameState(
    val setup: SetupState,
    val round: RoundState,
    val score: ScoreState,
    val agenda: AgendaState,
    val sheets: SheetsState,
    val frontier: FrontierState,
    val clock: ClockState,
) {
    companion object {
        /** Before the first act: no seats yet. */
        fun initial(catalog: Catalog) = GameState(
            setup = SetupState.initial(catalog),
            round = RoundState(),
            score = ScoreState(),
            agenda = AgendaState(),
            sheets = SheetsState(),
            frontier = FrontierState(),
            clock = ClockState(),
        )
    }
}
