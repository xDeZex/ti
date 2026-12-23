package orrery.app.ui.players

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import orrery.app.ui.design.QuietButton
import orrery.catalog.TechColor
import orrery.game.Seat
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.sheet.ResearchOption
import orrery.game.sheet.gainTech
import orrery.game.sheet.loseTech
import orrery.game.sheet.ownedTechs
import orrery.game.sheet.researchOptions
import orrery.game.sheet.techName

@Composable
internal fun Technologies(state: GameState, seat: Seat, onAct: (Command) -> Unit) {
    var adding by rememberSaveable(seat.id.index) { mutableStateOf(false) }
    Text("Technologies", style = MaterialTheme.typography.titleLarge)
    OwnedTechnologies(state, seat, onAct)
    QuietButton(if (adding) "Done" else "Add technology", { adding = !adding })
    if (adding) {
        val (now, other) = state.researchOptions(seat.id).partition { it.now }
        if (now.isNotEmpty()) {
            Text("Can research now", style = MaterialTheme.typography.titleMedium)
            Offered(state, seat, now, onAct)
        }
        if (other.isNotEmpty()) {
            Text("Others, to add anyway", style = MaterialTheme.typography.titleMedium)
            Offered(state, seat, other, onAct)
        }
    }
}

@Composable
private fun OwnedTechnologies(state: GameState, seat: Seat, onAct: (Command) -> Unit) {
    state.ownedTechs(seat.id)
        .groupBy { state.setup.ruleset.technology(it)?.color ?: TechColor.Colorless }
        .toSortedMap()
        .forEach { (color, owned) ->
            Text(color.label(), style = MaterialTheme.typography.labelLarge)
            owned.forEach { tech ->
                val name = state.techName(tech)
                QuietButton(
                    "$name  ✕",
                    { onAct { loseTech(seat.id, tech) } },
                    Modifier.fillMaxWidth().semantics { contentDescription = "${seat.name} has $name" },
                )
            }
        }
}

@Composable
private fun Offered(state: GameState, seat: Seat, options: List<ResearchOption>, onAct: (Command) -> Unit) {
    // The options come with those that cost a planet last, so a colour is grouped again here.
    options.groupBy { it.tech.color }.toSortedMap().forEach { (color, ofColor) ->
        Text(color.label(), style = MaterialTheme.typography.labelLarge)
        ofColor.forEach { option ->
            // Without the sheet's spacing, so that a note is read with the button above it.
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                QuietButton(option.tech.name, { onAct { gainTech(seat.id, option.tech.id) } }, Modifier.fillMaxWidth())
                option.note()?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            }
        }
    }
}

private fun ResearchOption.note(): String? = when {
    exhaust.isNotEmpty() -> "Exhaust ${exhaust.joinToString(" and ") { it.name }} for it"

    missing.isNotEmpty() -> "Lacks " + missing.entries.joinToString(" and ") { (color, count) ->
        "$count ${color.name.lowercase()}"
    }

    else -> null
}

private fun TechColor.label(): String = when (this) {
    TechColor.Blue -> "Blue · propulsion"
    TechColor.Green -> "Green · biotic"
    TechColor.Red -> "Red · warfare"
    TechColor.Yellow -> "Yellow · cybernetic"
    TechColor.UnitUpgrade -> "Unit upgrades"
    TechColor.Colorless -> "No colour"
}
