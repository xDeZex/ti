package orrery.app.ui.score

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.QuietButton
import orrery.app.ui.design.ScrollingPane
import orrery.app.ui.design.SeatTile
import orrery.game.event.GameEvent
import orrery.game.log.GameState
import orrery.game.round.activeSeat
import orrery.game.score.adjustPoints
import orrery.game.score.points

@Composable
fun ScoreScreen(state: GameState, onAct: (List<GameEvent>) -> Unit) = ScrollingPane {
    state.setup.seats.forEach { seat ->
        val points = state.points(seat.id)
        SeatTile(
            seat,
            active = seat.id == state.activeSeat(),
            passed = seat.id in state.round.passed,
            Modifier.fillMaxWidth(),
        ) {
            QuietButton(
                "−",
                { onAct(state.adjustPoints(seat.id, -1)) },
                Modifier.semantics { contentDescription = "${seat.name} minus 1" },
            )
            Text(
                "$points",
                Modifier.widthIn(min = 48.dp).semantics { contentDescription = "${seat.name} has $points" },
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.headlineLarge,
            )
            QuietButton(
                "+",
                { onAct(state.adjustPoints(seat.id, 1)) },
                Modifier.semantics { contentDescription = "${seat.name} plus 1" },
            )
        }
    }
}
