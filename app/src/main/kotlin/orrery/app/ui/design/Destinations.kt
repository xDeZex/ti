package orrery.app.ui.design

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** The four places of a game, in the order of its frame. */
private val GameIcons = listOf(OrreryIcons.Now, OrreryIcons.Score, OrreryIcons.Players, OrreryIcons.Tools)

/** The way around a game: a rail on the left where [LocalRail] says so, a bar at the bottom elsewhere. */
@Composable
fun Destinations(names: List<String>, selected: Int, icons: List<ImageVector> = GameIcons, onSelect: (Int) -> Unit) {
    Surface(Modifier.grouped(), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        if (LocalRail.current) {
            Column(Modifier.width(104.dp).fillMaxHeight().padding(vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
                names.forEachIndexed { index, name ->
                    // Less than its height where the window is too low for all of them.
                    val place = Modifier.weight(1f, fill = false).fillMaxWidth().height(72.dp)
                    Destination(name, icons.getOrNull(index), index == selected, place) { onSelect(index) }
                }
            }
        } else {
            Row(Modifier.fillMaxWidth()) {
                names.forEachIndexed { index, name ->
                    val place = Modifier.weight(1f).heightIn(min = 64.dp)
                    Destination(name, icons.getOrNull(index), index == selected, place) { onSelect(index) }
                }
            }
        }
    }
}

/** Brass is kept for the next act, so the selected one is told by the pill behind its icon and a heavier word. */
@Composable
private fun Destination(name: String, icon: ImageVector?, selected: Boolean, modifier: Modifier, onClick: () -> Unit) =
    Column(
        modifier.selectable(selected, role = Role.Tab, onClick = onClick).padding(vertical = 4.dp),
        Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
        Alignment.CenterHorizontally,
    ) {
        if (icon != null) {
            val pill = if (selected) MaterialTheme.colorScheme.surfaceContainerHighest else Color.Transparent
            Box(Modifier.size(56.dp, 28.dp).background(pill, CircleShape), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, Modifier.size(22.dp))
            }
        }
        val weight = if (selected) FontWeight.SemiBold else FontWeight.Medium
        Text(name, maxLines = 1, style = MaterialTheme.typography.labelLarge.copy(fontWeight = weight))
    }
