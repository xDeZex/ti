package orrery.app.ui.setup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.TextAction
import orrery.app.ui.design.grouped
import orrery.app.wakesOnTouch
import orrery.catalog.UnitType
import orrery.game.setup.FactionChecklist
import orrery.game.setup.UnitLine

/** What one faction's player takes and places before the game. */
@Composable
internal fun ChecklistDialog(checklist: FactionChecklist, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.wakesOnTouch().grouped(),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        confirmButton = {
            TextAction("Close", onDismiss)
        },
        title = { Text(checklist.name) },
        text = { Contents(checklist) },
    )
}

@Composable
private fun Contents(checklist: FactionChecklist) {
    Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(16.dp)) {
        Section("Starting units", checklist.units.map { it.text() } + checklist.placement)
        val choice = checklist.choice
        val chosen = choice?.let { listOf(it.rule) + it.options }.orEmpty()
        val technologies = checklist.technologies + chosen
        Section("Technologies", technologies.ifEmpty { listOf("None") })
        Section("Home planets", checklist.homePlanets)
        Section("Commodities", listOf("${checklist.commodities}"))
        checklist.startingBreakthrough?.let { Section("Breakthrough", listOf(it)) }
    }
}

@Composable
private fun Section(title: String, lines: List<String>) {
    Column {
        Text(title, style = MaterialTheme.typography.titleMedium)
        lines.forEach { Text(it, style = MaterialTheme.typography.bodyLarge) }
    }
}

private fun UnitLine.text(): String {
    val unit = when (type) {
        UnitType.WarSun -> "War Sun"
        UnitType.SpaceDock -> "Space Dock"
        UnitType.Pds -> "PDS"
        else -> type.name
    }
    return "$count × $unit"
}
