package orrery.app.ui.frontier

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.QuietButton
import orrery.game.frontier.giveStyx
import orrery.game.frontier.loseStyx
import orrery.game.frontier.styxHolder
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.setup.isEliminated
import orrery.game.setup.seat
import orrery.game.setup.seatsPlaying

/** Who holds Styx; a tap on another player hands it over, point and all. */
@Composable
internal fun Styx(state: GameState, onAct: (Command) -> Unit) {
    val holder = state.styxHolder()?.let(state::seat)
    Card(Modifier.fillMaxWidth()) {
        Text("Styx", style = MaterialTheme.typography.titleLarge)
        Text("A point for as long as it is held. Tap who takes it.", style = MaterialTheme.typography.bodyMedium)
        if (holder == null) {
            Text("Nobody holds it", style = MaterialTheme.typography.titleMedium)
        } else {
            SeatName(holder, state.isEliminated(holder.id))
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            state.seatsPlaying().filter { it != holder }.forEach { seat ->
                SeatChoice(seat, "Styx goes to ${seat.name}") { onAct { giveStyx(seat.id) } }
            }
            if (holder != null) {
                QuietButton(
                    "Lose point",
                    { onAct { loseStyx() } },
                    Modifier.semantics { contentDescription = "Lose point: Styx" },
                )
            }
        }
    }
}
