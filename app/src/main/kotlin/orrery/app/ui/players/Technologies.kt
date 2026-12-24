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
import orrery.app.ui.design.isCrowded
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
    var adding by rememberSaveable { mutableStateOf(false) }
    Section("Technologies", action = { AddAction("Add technology to ${seat.name}") { adding = true } }) {
        val owned = state.ownedTechs(seat.id)
            .sortedBy { state.setup.ruleset.technology(it)?.color ?: TechColor.Colorless }
        if (owned.isEmpty()) Line("None yet")
        owned.forEach { tech ->
            val name = state.techName(tech)
            ListRow(
                name,
                onClick = null,
                modifier = Modifier.semantics { contentDescription = "${seat.name} has $name" },
                support = (state.setup.ruleset.technology(tech)?.color ?: TechColor.Colorless).label(),
                trailing = { RemoveMenu(name) { onAct { loseTech(seat.id, tech) } } },
            )
        }
    }
    if (adding) {
        AddSheet("add technology", seat, { adding = false }) { Offered(state, seat, onAct) }
    }
}

@Composable
private fun Offered(state: GameState, seat: Seat, onAct: (Command) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    SearchField("Technology name", query, { query = it })
    val (now, other) = state.researchOptions(seat.id)
        .filter { it.tech.name.contains(query.trim(), ignoreCase = true) }
        .partition { it.now }

    @Composable
    fun group(title: String, options: List<ResearchOption>) {
        if (options.isEmpty()) return
        // With the keyboard up in a low window the title would push the first match out of sight.
        Section(title.takeUnless { isCrowded() && options === now }) {
            // The options come with those that cost a planet last, so they are put in order of colour again.
            options.sortedBy { it.tech.color }.forEach { option ->
                ListRow(
                    option.tech.name,
                    {
                        onAct { gainTech(seat.id, option.tech.id) }
                        query = ""
                    },
                    support = listOfNotNull(option.tech.color.label(), option.note()).joinToString(" · "),
                )
            }
        }
    }

    group("Can research now", now)
    group("Others, to add anyway", other)
    if (now.isEmpty() && other.isEmpty()) Section(null) { Line("No other technology by that name.") }
}

private fun ResearchOption.note(): String? = when {
    !tech.researchable -> "Cannot be researched, only gained"

    exhaust.isNotEmpty() -> "Exhaust ${exhaust.joinToString(" and ") { it.name }} for it"

    missing.isNotEmpty() -> "Lacks " + missing.entries.joinToString(" and ") { (color, count) ->
        "$count ${color.name.lowercase()}"
    } + inheritanceCost?.let { ", or $it resources with Inheritance Systems" }.orEmpty()

    else -> null
}

private fun TechColor.label(): String = when (this) {
    TechColor.Blue -> "Blue · propulsion"
    TechColor.Green -> "Green · biotic"
    TechColor.Red -> "Red · warfare"
    TechColor.Yellow -> "Yellow · cybernetic"
    TechColor.UnitUpgrade -> "Unit upgrade"
    TechColor.Colorless -> "No colour"
}
