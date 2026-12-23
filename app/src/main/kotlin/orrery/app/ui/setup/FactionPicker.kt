package orrery.app.ui.setup

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.Page
import orrery.app.ui.design.QuietButton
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
) {
    var search by rememberSaveable { mutableStateOf("") }
    val wanted = search.trim()
    val found = factions
        .filter { it.name.contains(wanted, ignoreCase = true) || it.shortName.contains(wanted, ignoreCase = true) }
        .sortedBy { it.name.removePrefix("The ") }
    BackHandler(onBack = onBack)
    Page { expanded ->
        QuietButton("Back", onBack)
        Text("Faction of $player", style = MaterialTheme.typography.headlineLarge)
        onRandom?.let { QuietButton("Random faction", it) }
        OutlinedTextField(search, {
            search = it
        }, Modifier.fillMaxWidth(), label = { Text("Search") }, singleLine = true)
        val item = if (expanded) Modifier.width(360.dp) else Modifier.fillMaxWidth()
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (chosen != null && wanted.isEmpty()) Entry("No faction", false, item) { onChoose(null) }
            found.forEach { faction ->
                // A Keleres variant takes a home, and with it that faction's place at the table.
                val home = factions.find { it.id == faction.excludesFaction }?.name
                val note = home?.let { "Takes the home of $it, which then cannot play" }
                Entry(faction.name, faction.id == chosen, item, note) { onChoose(faction.id) }
            }
        }
        if (found.isEmpty()) Text("No faction by that name.", style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun Entry(text: String, selected: Boolean, modifier: Modifier, note: String? = null, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier.heightIn(min = 56.dp).selectable(selected, role = Role.Button, onClick = onClick),
        shape = MaterialTheme.shapes.small,
        color = if (selected) colors.surfaceContainerHighest else colors.surfaceContainer,
    ) {
        Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), Alignment.CenterStart) {
            Column {
                Text(text, style = MaterialTheme.typography.titleMedium)
                note?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            }
        }
    }
}
