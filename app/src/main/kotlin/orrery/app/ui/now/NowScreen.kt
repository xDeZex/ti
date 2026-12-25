package orrery.app.ui.now

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.ui.Modifier
import orrery.app.ui.design.ActionPane
import orrery.app.ui.design.Chevron
import orrery.app.ui.design.ListRow
import orrery.app.ui.design.LocalExpanded
import orrery.app.ui.design.LocalReadOnly
import orrery.app.ui.design.PrimaryButton
import orrery.app.ui.design.ReopenRow
import orrery.app.ui.design.Section
import orrery.app.ui.design.StageHead
import orrery.app.ui.design.TwoPanes
import orrery.app.ui.design.rememberForAgenda
import orrery.app.ui.design.rememberGuard
import orrery.catalog.Objective
import orrery.game.Seat
import orrery.game.SeatId
import orrery.game.clock.onTheMove
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.round.Phase
import orrery.game.round.StatusStep
import orrery.game.round.stepsToDo
import orrery.game.round.turnId
import orrery.game.score.isOver
import orrery.game.score.winnerStands
import orrery.game.setup.factionName
import orrery.game.setup.seat

/**
 * The act of this moment, or the winner once the game is over. [agenda] is the agenda phase's panel; it is given the
 * seat whose ballot lies open in a sheet, which the votes in the side pane set too. [scoring] what the
 * status phase scores with and [reveal] its search for a card, which round 1 also enters those of setup with; [onScore]
 * opens the score for a strategy card that brings points. [onPlayer] opens a seat's sheet, and [onAttack] starts a battle of the active seat
 * against another. [onSummary] leads on from a game that is over; where there is
 * nowhere to go, as in the table view, it is null, as is [onHome], which leaves such a game for Home. An expanded
 * window has a quiet pane beside it unless [side] is false.
 */
@Composable
fun NowScreen(
    state: GameState,
    onAct: (Command) -> Unit,
    agenda: @Composable (balloting: MutableState<SeatId?>) -> Unit,
    scoring: @Composable () -> Unit = {},
    reveal: @Composable (onPick: (Objective) -> Unit, onClose: () -> Unit) -> Unit = { _, _ -> },
    onScore: () -> Unit = {},
    onPlayer: ((SeatId) -> Unit)? = null,
    onAttack: ((SeatId) -> Unit)? = null,
    onSummary: (() -> Unit)? = null,
    onHome: (() -> Unit)? = null,
    side: Boolean = true,
) {
    val beside = side && LocalExpanded.current
    val busy = rememberGuard(state.moment())
    // A vote that is cast or changed closes the sheet.
    val balloting = rememberForAgenda<SeatId?>(state, null)
    val main = @Composable {
        val winner = state.score.winner?.let(state::seat)
        if (winner != null) {
            OverPanel(state, winner, onAct, onPlayer, onSummary, onHome, beside)
        } else {
            when (state.round.phase) {
                Phase.Strategy -> StrategyPanel(state, onAct, reveal, onPlayer, beside, busy)
                Phase.Action -> ActionPanel(state, onAct, onScore, onPlayer, onAttack, beside, busy)
                Phase.Status -> StatusPanel(state, onAct, scoring, reveal, beside, busy)
                Phase.Agenda -> agenda(balloting)
            }
        }
    }
    if (side) TwoPanes(side = { SidePane(state, onPlayer, onAttack) { balloting.value = it } }, main = main) else main()
}

/**
 * What the stage is about. Whenever it changes, the dock holds other acts in the same place, so a second tap meant for
 * the last one must not reach them.
 */
private fun GameState.moment(): List<Any?> = listOf(
    round.number,
    round.phase,
    score.winner,
    onTheMove(),
    // The same seat again, where it is alone in the round.
    turnId(),
    round.strategicAction?.card,
    // The steps at the table are one stage.
    stepsToDo().firstOrNull()?.coerceAtMost(StatusStep.DrawActionCards),
)

/** To look at, and to put a cast vote right; what is tapped next is always in the main pane. */
@Composable
private fun SidePane(
    state: GameState,
    onPlayer: ((SeatId) -> Unit)?,
    onAttack: ((SeatId) -> Unit)?,
    onChangeVote: (SeatId) -> Unit,
) = when {
    state.isOver() -> SeatOrder(state, onPlayer)

    state.round.phase == Phase.Status -> StatusSteps(state)

    state.round.phase == Phase.Agenda -> AgendaSide(state, onChangeVote)

    // The strategy and action phases, where most laws bite.
    else -> {
        SeatOrder(state, onPlayer, onAttack)
        LawsInPlay(state)
    }
}

/**
 * Nothing left to play: whoever wants to play on takes the end back. The way to is here only where the score has
 * changed under the winner; declaring one, and taking it back, stays the table's act.
 */
@Composable
private fun OverPanel(
    state: GameState,
    winner: Seat,
    onAct: (Command) -> Unit,
    onPlayer: ((SeatId) -> Unit)?,
    onSummary: (() -> Unit)?,
    onHome: (() -> Unit)?,
    beside: Boolean,
) = ActionPane(
    dock = if (onSummary != null) {
        ({ Acts(null) { PrimaryButton("Game summary", onSummary, Modifier.fillMaxWidth()) } })
    } else {
        null
    },
    leads = true,
) {
    StageHead(winner.doing("has won"), support = state.factionName(winner.id), next = null)
    if (!LocalReadOnly.current && !state.winnerStands()) Section("Game") { ReopenRow(state, winner, onAct) }
    if (!beside) SeatOrder(state, onPlayer)
    if (onHome != null) {
        Section(null) {
            ListRow("All games", onHome, support = "Back to Home; this game is kept", trailing = { Chevron() })
        }
    }
}
