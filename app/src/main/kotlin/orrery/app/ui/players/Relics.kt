package orrery.app.ui.players

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import orrery.app.ui.design.ListRow
import orrery.app.ui.design.SearchField
import orrery.app.ui.design.Section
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
    var adding by rememberSaveable { mutableStateOf(false) }
    // A held relic stays shown even if the game's boxes were since changed.
    if (state.setup.ruleset.relics().isEmpty() && state.relicsOf(seat.id).isEmpty()) return
    Section("Relics", action = { AddAction("Add relic to ${seat.name}") { adding = true } }) {
        if (state.relicsOf(seat.id).isEmpty()) Line("None yet")
        state.relicsOf(seat.id).forEach { id ->
            val name = state.relicName(id)
            ListRow(
                name,
                onClick = null,
                modifier = Modifier.semantics { contentDescription = "${seat.name} has $name" },
                support = state.setup.ruleset.relic(id)?.summary,
                trailing = { RemoveMenu(name) { onAct { loseRelic(seat.id, id) } } },
            )
        }
    }
    if (adding) {
        AddSheet("add relic", seat, { adding = false }) { Offered(state, seat, onAct) }
    }
}

@Composable
private fun Offered(state: GameState, seat: Seat, onAct: (Command) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    SearchField("Relic name", query, { query = it })
    val found = state.relicsFor(seat.id).filter { it.name.contains(query.trim(), ignoreCase = true) }
    Section(null) {
        if (found.isEmpty()) Line("No relic to add.")
        found.forEach { relic ->
            val holder = state.relicHolder(relic.id)
            ListRow(
                relic.name,
                {
                    onAct { gainRelic(seat.id, relic.id, from = holder) }
                    query = ""
                },
                support = holder?.let { "${state.nameOf(it)} has it" },
            )
        }
    }
}
