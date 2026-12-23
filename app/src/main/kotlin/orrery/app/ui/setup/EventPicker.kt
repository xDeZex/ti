package orrery.app.ui.setup

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.Page
import orrery.app.ui.design.QuietButton
import orrery.catalog.GalacticEvent
import orrery.catalog.GalacticEventId

/** The galactic events in play, any number of [events]. */
@Composable
internal fun EventPicker(
    events: List<GalacticEvent>,
    chosen: Set<GalacticEventId>,
    onChoose: (Set<GalacticEventId>) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    Page {
        QuietButton("Done", onBack)
        Text("Galactic events", style = MaterialTheme.typography.headlineLarge)
        events.forEach { event ->
            val on = event.id in chosen
            val colors = MaterialTheme.colorScheme
            Surface(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).toggleable(on, role = Role.Checkbox) {
                    onChoose(if (it) chosen + event.id else chosen - event.id)
                },
                shape = MaterialTheme.shapes.small,
                color = if (on) colors.surfaceContainerHighest else colors.surfaceContainer,
            ) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(4.dp)) {
                    Text(if (on) "✓ ${event.name}" else event.name, style = MaterialTheme.typography.titleMedium)
                    Text(event.summary, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
