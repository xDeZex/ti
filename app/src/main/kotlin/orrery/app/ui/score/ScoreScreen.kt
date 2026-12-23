package orrery.app.ui.score

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.QuietButton
import orrery.app.ui.design.ScrollingPane
import orrery.game.event.GameEvent
import orrery.game.log.GameState
import orrery.game.score.adjustPoints
import orrery.game.score.points

@Composable
fun ScoreScreen(state: GameState, onAct: (List<GameEvent>) -> Unit) = ScrollingPane {
    state.setup.seats.forEach { seat ->
        val points = state.points(seat.id)
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Text(seat.name, Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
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
