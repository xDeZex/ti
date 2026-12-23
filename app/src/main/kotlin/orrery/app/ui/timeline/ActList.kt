package orrery.app.ui.timeline

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import orrery.app.SessionState
import orrery.app.ui.design.PrimaryButton
import orrery.app.ui.design.QuietButton
import orrery.game.log.TimelineEntry
import orrery.game.log.timeline

/** Every live act by round, newest first, with a way back to any of them unless the game is read-only. */
@Composable
internal fun ActList(session: SessionState, onUndo: (steps: Int) -> Unit, modifier: Modifier = Modifier) {
    val entries = remember(session.log) { timeline(session.catalog, session.log.liveActs) }
    // The rewind being looked at, as a count of acts; any change to the log drops it.
    var rewind by remember(session.log) { mutableStateOf<Int?>(null) }
    val type = MaterialTheme.typography
    LazyColumn(modifier.widthIn(max = 720.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Neighbours of one round stand under one heading.
        entries.forEachIndexed { index, entry ->
            if (entry.round != entries.getOrNull(index - 1)?.round) {
                item { Text("Round ${entry.round}", style = type.titleLarge) }
            }
            item {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 64.dp),
                    Arrangement.spacedBy(12.dp),
                    Alignment.CenterVertically,
                ) {
                    Text(entry.text, Modifier.weight(1f), style = type.bodyLarge)
                    if (!session.readOnly && entry.undoes > 0) {
                        QuietButton(
                            "Rewind to here",
                            { rewind = entry.undoes },
                            Modifier.semantics { contentDescription = "Rewind to here: ${entry.text}" },
                        )
                    }
                }
            }
        }
    }
    rewind?.let { steps ->
        RewindPreview(
            entries.take(steps),
            // Read again on the tap: a second quick tap finds nothing left to do.
            onRewind = {
                rewind?.let {
                    rewind = null
                    onUndo(it)
                }
            },
            onCancel = { rewind = null },
        )
    }
}

/** Exactly what a rewind would withdraw, newest first, before it does. */
@Composable
private fun RewindPreview(undone: List<TimelineEntry>, onRewind: () -> Unit, onCancel: () -> Unit) {
    val count = if (undone.size == 1) "1 act" else "${undone.size} acts"
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Undo $count?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                undone.forEach { Text("Round ${it.round}: ${it.text}", style = MaterialTheme.typography.bodyLarge) }
                Text(
                    "Redo brings them back one at a time, until something new is done.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        },
        confirmButton = { PrimaryButton("Rewind", onRewind) },
        dismissButton = { QuietButton("Cancel", onCancel) },
    )
}
