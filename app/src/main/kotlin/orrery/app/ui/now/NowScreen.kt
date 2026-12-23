package orrery.app.ui.now

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.PrimaryButton
import orrery.app.ui.design.QuietButton
import orrery.app.ui.design.ScrollingPane
import orrery.game.SeatId
import orrery.game.agenda.AGENDAS_PER_ROUND
import orrery.game.agenda.agendasDone
import orrery.game.agenda.secondVote
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.round.Phase
import orrery.game.round.nextRound
import orrery.game.setup.nameOf

/**
 * The panel of the current phase, or the winner once the game is over. [agenda] is the agenda phase's; [score] stands
 * beside it where there is room, and otherwise [onScore] opens it when it is time to score. [onSummary] leads on from a
 * game that is over; where there is nowhere to go, as in the table view, it is null.
 */
@Composable
fun NowScreen(
    state: GameState,
    onAct: (Command) -> Unit,
    agenda: @Composable () -> Unit,
    score: (@Composable () -> Unit)? = null,
    onScore: () -> Unit = {},
    onSummary: (() -> Unit)? = null,
) {
    Row {
        Box(Modifier.weight(1f)) {
            val winner = state.score.winner
            if (winner != null) {
                WinnerPanel(state, winner, onSummary)
            } else {
                PhasePanel(state, onAct, agenda, onScore.takeIf { score == null })
            }
        }
        if (score != null) Box(Modifier.weight(1f)) { score() }
    }
}

@Composable
private fun PhasePanel(
    state: GameState,
    onAct: (Command) -> Unit,
    agenda: @Composable () -> Unit,
    onScore: (() -> Unit)?,
) = when (state.round.phase) {
    Phase.Strategy -> StrategyPanel(state, onAct)
    Phase.Action -> ActionPanel(state, onAct, onScore)
    Phase.Status -> StatusPanel(state, onAct, onScore)
    Phase.Agenda -> AgendaPhase(state, onAct, agenda)
}

/** Nothing left to play: whoever wants to play on takes the end back. */
@Composable
private fun WinnerPanel(state: GameState, winner: SeatId, onSummary: (() -> Unit)?) = ScrollingPane {
    Headline(state, above = "Round ${state.round.number}", title = "${state.nameOf(winner)} has won", seat = winner)
    if (onSummary != null) PrimaryButton("Game summary", onSummary, Modifier.fillMaxWidth())
}

/** The way out of the agenda phase stands below its panel, and is the thing to tap once the agendas are done. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AgendaPhase(state: GameState, onAct: (Command) -> Unit, agenda: @Composable () -> Unit) = Column {
    Box(Modifier.weight(1f)) { agenda() }
    // In the middle of a vote it would only be in the way, and under what is typed a slip would end the phase.
    if (state.agenda.open != null || WindowInsets.isImeVisible) return@Column
    val text = "Start round ${state.round.number + 1}"
    val start = { onAct { nextRound() } }
    val place = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
    if (state.agendasDone() < AGENDAS_PER_ROUND || state.secondVote() != null) {
        QuietButton(text, start, place)
    } else {
        PrimaryButton(text, start, place)
    }
}
