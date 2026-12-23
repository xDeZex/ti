package orrery.app.ui.design

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/** The way around a game: a rail on the left where [LocalRail] says so, a bar at the bottom elsewhere. */
@Composable
fun Destinations(names: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        if (LocalRail.current) {
            Column(Modifier.width(120.dp).fillMaxHeight().padding(vertical = 16.dp), Arrangement.spacedBy(8.dp)) {
                names.forEachIndexed { index, name ->
                    // Less than its height where the window is too low for all of them.
                    val place = Modifier.weight(1f, fill = false).fillMaxWidth().height(72.dp)
                    Destination(name, index == selected, place) { onSelect(index) }
                }
            }
        } else {
            Row(Modifier.fillMaxWidth()) {
                names.forEachIndexed { index, name ->
                    Destination(name, index == selected, Modifier.weight(1f).height(56.dp)) { onSelect(index) }
                }
            }
        }
    }
}

/** Brass is kept for the primary action, so the selected one is told by its lighter ground. */
@Composable
private fun Destination(name: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier.selectable(selected, role = Role.Tab, onClick = onClick),
        color = if (selected) colors.onSurface else colors.surfaceContainer,
        contentColor = if (selected) colors.surface else colors.onSurface,
    ) {
        Box(contentAlignment = Alignment.Center) { Text(name, style = MaterialTheme.typography.titleMedium) }
    }
}
