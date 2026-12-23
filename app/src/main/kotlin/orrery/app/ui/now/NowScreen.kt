package orrery.app.ui.now

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.PrimaryButton
import orrery.app.ui.design.QuietButton
import orrery.app.ui.design.ScrollingPane
import orrery.game.event.GameEvent
import orrery.game.log.GameState
import orrery.game.round.Phase
import orrery.game.round.activeSeat
import orrery.game.round.endTurn
import orrery.game.round.nextRound
import orrery.game.round.nextSeat
import orrery.game.round.pass
import orrery.game.setup.nameOf

/** The panel of the current phase. [agenda] is the agenda phase's; [score] stands beside it where there is room. */
@Composable
fun NowScreen(
    state: GameState,
    onAct: (List<GameEvent>) -> Unit,
    agenda: @Composable () -> Unit,
    score: (@Composable () -> Unit)? = null,
) {
    Row {
        Box(Modifier.weight(1f)) {
            if (state.round.phase == Phase.Agenda) agenda() else ActionPanel(state, onAct)
        }
        if (score != null) Box(Modifier.weight(1f)) { score() }
    }
}

@Composable
private fun ActionPanel(state: GameState, onAct: (List<GameEvent>) -> Unit) = ScrollingPane {
    val active = state.activeSeat()
    Text("Round ${state.round.number}", style = MaterialTheme.typography.titleLarge)
    if (active == null) {
        Text("Everyone has passed", style = MaterialTheme.typography.displayMedium)
        PrimaryButton("Next round", { onAct(nextRound()) })
        return@ScrollingPane
    }
    Text(state.nameOf(active), style = MaterialTheme.typography.displayLarge)
    state.nextSeat()?.let { Text("Next: ${state.nameOf(it)}", style = MaterialTheme.typography.titleLarge) }
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        PrimaryButton("End turn", { onAct(state.endTurn()) })
        QuietButton("Pass", { onAct(state.pass()) })
    }
}
