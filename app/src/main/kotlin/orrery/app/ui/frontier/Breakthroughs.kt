package orrery.app.ui.frontier

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.QuietButton
import orrery.game.frontier.breakthrough
import orrery.game.frontier.hasBreakthrough
import orrery.game.frontier.setBreakthrough
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.setup.isEliminated

/** Who has their breakthrough. A first slice brings it by itself; the buttons are for the other ways and mistakes. */
@Composable
internal fun Breakthroughs(state: GameState, onAct: (Command) -> Unit) {
    val type = MaterialTheme.typography
    Text("Breakthroughs", style = type.headlineMedium)
    Cells(state.setup.seats) { seat, modifier ->
        val owned = state.hasBreakthrough(seat.id)
        val card = state.breakthrough(seat.id)
        val out = state.isEliminated(seat.id)
        Card(modifier) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    SeatName(seat, out)
                    val name = card?.name ?: "Breakthrough"
                    Text(if (owned) "$name ✓" else "$name, not gained yet", style = type.titleMedium)
                }
                val verb = if (owned) "Remove" else "Gain"
                if (owned || !out) {
                    QuietButton(
                        verb,
                        { onAct { setBreakthrough(seat.id, !owned) } },
                        Modifier.semantics { contentDescription = "$verb ${seat.name}'s breakthrough" },
                    )
                }
            }
            if (owned && card != null) Text(card.summary, style = type.bodyMedium)
        }
    }
}
