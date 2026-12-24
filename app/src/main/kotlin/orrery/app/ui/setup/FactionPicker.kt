package orrery.app.ui.setup

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import orrery.app.ui.design.ListRow
import orrery.app.ui.design.Padded
import orrery.app.ui.design.SearchField
import orrery.app.ui.design.Section
import orrery.catalog.Faction
import orrery.catalog.FactionId

/** One seat's faction, out of [factions], which are those still open to it. Choosing none is a choice too. */
@Composable
internal fun FactionPicker(
    player: String,
    factions: List<Faction>,
    chosen: FactionId?,
    onChoose: (FactionId?) -> Unit,
    onBack: () -> Unit,
    onRandom: (() -> Unit)? = null,
    /** Those another player's choice rules out, with that player's name where it is theirs, for a search to say so. */
    taken: List<Pair<Faction, String?>> = emptyList(),
    inGame: Boolean = false,
) {
    var search by rememberSaveable { mutableStateOf("") }
    val wanted = search.trim()
    val asked = { faction: Faction ->
        faction.name.contains(wanted, ignoreCase = true) || faction.shortName.contains(wanted, ignoreCase = true)
    }
    val found = factions
        .filter(asked)
        .sortedBy { it.name.removePrefix("The ") }
    Picker("Faction of $player", onBack, inGame) {
        val none = chosen != null && wanted.isEmpty()
        if (onRandom != null || none) {
            Section(null) {
                onRandom?.let { ListRow("Random faction", it) }
                if (none) ListRow("No faction", { onChoose(null) })
            }
        }
        Section(null) { Padded { SearchField("Search", search) { search = it } } }
        if (found.isEmpty()) {
            val other = taken.find { asked(it.first) }
            val why = when {
                other == null -> "No faction by that name."
                other.second == null -> "${other.first.name} is taken."
                else -> "${other.second} has ${other.first.name}."
            }
            Text(why, style = MaterialTheme.typography.bodyLarge)
        } else {
            Section(null) {
                found.forEach { faction ->
                    // A Keleres variant takes a home, and with it that faction's place at the table.
                    val home = factions.find { it.id == faction.excludesFaction }?.name
                    val on = faction.id == chosen
                    ListRow(
                        faction.name,
                        { onChoose(faction.id) },
                        support = home?.let { "Takes the home of $it, which then cannot play" },
                        trailing = if (on) ({ Tick() }) else null,
                        selected = on,
                    )
                }
            }
        }
    }
}
