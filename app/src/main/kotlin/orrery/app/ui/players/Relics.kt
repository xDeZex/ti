package orrery.app.ui.players

import androidx.compose.foundation.layout.fillMaxWidth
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
import orrery.app.ui.design.QuietButton
import orrery.game.Seat
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.setup.nameOf
import orrery.game.sheet.gainRelic
import orrery.game.sheet.loseRelic
import orrery.game.sheet.relicHolder
import orrery.game.sheet.relicName
import orrery.game.sheet.relicsFor
import orrery.game.sheet.relicsOf

@Composable
internal fun RelicList(state: GameState, seat: Seat, onAct: (Command) -> Unit) {
    var adding by rememberSaveable(seat.id.index) { mutableStateOf(false) }
    // A held relic stays shown even if the game's boxes were since changed.
    if (state.setup.ruleset.relics().isEmpty() && state.relicsOf(seat.id).isEmpty()) return
    Text("Relics", style = MaterialTheme.typography.titleLarge)
    state.relicsOf(seat.id).forEach { id ->
        val name = state.relicName(id)
        QuietButton(
            "$name  ✕",
            { onAct { loseRelic(seat.id, id) } },
            Modifier.fillMaxWidth().semantics { contentDescription = "${seat.name} has $name" },
        )
        state.setup.ruleset.relic(id)?.let { Text(it.summary, style = MaterialTheme.typography.bodyMedium) }
    }
    QuietButton(if (adding) "Done" else "Add relic", { adding = !adding })
    if (adding) {
        state.relicsFor(seat.id).forEach { relic ->
            val holder = state.relicHolder(relic.id)?.let { " (${state.nameOf(it)} has it)" }.orEmpty()
            val gain = {
                onAct { gainRelic(seat.id, relic.id) }
                // Relics come one at a time, and the list is longer than the screen.
                adding = false
            }
            QuietButton(relic.name + holder, gain, Modifier.fillMaxWidth())
        }
    }
}
