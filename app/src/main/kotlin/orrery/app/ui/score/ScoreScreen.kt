package orrery.app.ui.score

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.QuietButton
import orrery.app.ui.design.ScrollingPane
import orrery.app.ui.design.SeatTile
import orrery.game.SeatId
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.round.activeSeat
import orrery.game.score.adjustPoints
import orrery.game.score.points
import orrery.game.score.reopenGame
import orrery.game.score.standings
import orrery.game.setup.isEliminated
import orrery.game.setup.nameOf
import orrery.game.setup.seat

/** The standings, the objectives and the seats; a tap on a standing shows that seat's ledger in their place. */
@Composable
fun ScoreScreen(state: GameState, onAct: (Command) -> Unit) {
    var open by rememberSaveable { mutableStateOf<Int?>(null) }
    val seat = open?.let { state.seat(SeatId(it)) }
    if (seat == null) {
        ScoreBoard(state, onAct) { open = it.index }
    } else {
        SeatLedger(state, seat, onAct) { open = null }
    }
}

@Composable
private fun ScoreBoard(state: GameState, onAct: (Command) -> Unit, onOpen: (SeatId) -> Unit) = ScrollingPane {
    state.score.winner?.let { winner ->
        Text("${state.nameOf(winner)} wins", style = MaterialTheme.typography.headlineLarge)
        QuietButton("Reopen game", { onAct { reopenGame() } })
    }
    Standings(state, onOpen)
    ObjectiveBoard(state, onAct, state.setup.seats)
    Text("Adjust by hand", style = MaterialTheme.typography.titleLarge)
    state.setup.seats.forEach { seat ->
        val points = state.points(seat.id)
        val out = state.isEliminated(seat.id)
        SeatTile(
            seat,
            active = seat.id == state.activeSeat(),
            passed = seat.id in state.round.passed,
            Modifier.fillMaxWidth(),
            out = out,
        ) {
            if (!out) {
                QuietButton(
                    "−",
                    { onAct { adjustPoints(seat.id, -1) } },
                    Modifier.semantics { contentDescription = "${seat.name} minus 1" },
                )
            }
            Text(
                "$points",
                Modifier.widthIn(min = 48.dp).semantics { contentDescription = "${seat.name} has $points" },
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.headlineLarge,
            )
            if (!out) {
                QuietButton(
                    "+",
                    { onAct { adjustPoints(seat.id, 1) } },
                    Modifier.semantics { contentDescription = "${seat.name} plus 1" },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Standings(state: GameState, onOpen: (SeatId) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        state.standings().forEachIndexed { index, standing ->
            SeatButton(
                standing.seat,
                standing.seat.name,
                { onOpen(standing.seat.id) },
                Modifier.semantics {
                    contentDescription = "${index + 1}. ${standing.seat.name} ${standing.points}"
                },
                points = standing.points,
                out = state.isEliminated(standing.seat.id),
            )
        }
    }
}
