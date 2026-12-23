package orrery.app.ui.timeline

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import orrery.app.SessionState
import orrery.app.ui.design.PrimaryButton
import orrery.app.ui.design.SecondaryButton
import orrery.app.ui.design.TextAction
import orrery.app.ui.design.grouped
import orrery.app.ui.design.rowHeight
import orrery.app.ui.design.sideMargin
import orrery.app.ui.design.tile
import orrery.app.wakesOnTouch
import orrery.game.log.TimelineEntry
import orrery.game.log.timeline

/** On each act of the list, so that a test can count them and reach one by its place. */
internal const val ACT = "act"

/**
 * Acts to a line. One would show half as many: a row is as high as a finger needs, so only the width is left to share.
 */
private const val ACROSS = 2

/** A round's heading, or one line of its acts. */
private sealed interface Line {
    data class Heading(val round: Int) : Line

    data class Acts(val entries: List<TimelineEntry>) : Line
}

private fun lines(entries: List<TimelineEntry>): List<Line> = buildList {
    var from = 0
    while (from < entries.size) {
        val round = entries[from].round
        var to = from
        while (to < entries.size && entries[to].round == round) to++
        add(Line.Heading(round))
        entries.subList(from, to).chunked(ACROSS).forEach { add(Line.Acts(it)) }
        from = to
    }
}

/**
 * Every live act by round, newest first, read from the left. A tap opens an act where it stands, with the way back to
 * it, unless the game is read-only.
 */
@Composable
internal fun ActList(session: SessionState, onUndo: (steps: Int) -> Unit, modifier: Modifier = Modifier) {
    val entries = remember(session.log) { timeline(session.catalog, session.log.liveActs) }
    val lines = remember(entries) { lines(entries) }
    // Both are counts of acts, which any change to the log makes meaningless: the act opened, and the rewind asked for.
    var open by remember(session.log) { mutableStateOf<Int?>(null) }
    var rewind by remember(session.log) { mutableStateOf<Int?>(null) }
    BackHandler(enabled = open != null) { open = null }
    LazyColumn(
        modifier
            .padding(horizontal = sideMargin())
            .widthIn(max = 640.dp)
            .fillMaxSize()
            .grouped(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        lines.forEach { line ->
            item {
                when (line) {
                    is Line.Heading -> Text(
                        "Round ${line.round}",
                        Modifier.padding(top = 4.dp).semantics { heading() },
                        style = MaterialTheme.typography.titleLarge,
                    )

                    is Line.Acts -> ActLine(
                        line.entries,
                        open,
                        // The latest act has nothing after it to take back.
                        tappable = { !session.readOnly && it.undoes > 0 },
                        onOpen = { open = it.undoes.takeIf { undoes -> undoes != open } },
                        onRewind = { rewind = it },
                    )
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

/** [entries] side by side, and under them the one of them that is [open]. */
@Composable
private fun ActLine(
    entries: List<TimelineEntry>,
    open: Int?,
    tappable: (TimelineEntry) -> Boolean,
    onOpen: (TimelineEntry) -> Unit,
    onRewind: (steps: Int) -> Unit,
) = Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(4.dp)) {
        entries.forEach {
            val tap = if (tappable(it)) ({ onOpen(it) }) else null
            ActCell(it.text, it.undoes == open, tap, Modifier.weight(1f).fillMaxHeight())
        }
        repeat(ACROSS - entries.size) { Spacer(Modifier.weight(1f)) }
    }
    entries.firstOrNull { it.undoes == open && tappable(it) }?.let { entry ->
        Opened(entry) { onRewind(entry.undoes) }
    }
}

/** One act. Without an [onClick] it only informs, and stands on no tappable ground. */
@Composable
private fun ActCell(text: String, open: Boolean, onClick: (() -> Unit)?, modifier: Modifier) {
    val ground = if (onClick == null) {
        Modifier.tile(ground = MaterialTheme.colorScheme.surfaceContainerLow, line = null)
    } else {
        Modifier.tile(open).clickable(role = Role.Button, onClick = onClick).semantics { selected = open }
    }
    Box(
        modifier
            .testTag(ACT)
            .heightIn(min = rowHeight())
            .then(ground)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}

/** What can be done with the act that was tapped. */
@Composable
private fun Opened(entry: TimelineEntry, onRewind: () -> Unit) {
    val view = remember { BringIntoViewRequester() }
    // Under the last line in sight it would open out of sight.
    LaunchedEffect(Unit) { view.bringIntoView() }
    Row(
        Modifier
            .bringIntoViewRequester(view)
            .fillMaxWidth()
            .tile(ground = MaterialTheme.colorScheme.surfaceContainerLow, line = null)
            .padding(12.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        Text(
            "Takes back ${acts(entry.undoes)}",
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
        )
        SecondaryButton(
            "Rewind to here",
            onRewind,
            Modifier.semantics { contentDescription = "Rewind to here: ${entry.text}" },
        )
    }
}

private fun acts(count: Int) = if (count == 1) "1 act" else "$count acts"

/** Exactly what a rewind would withdraw, newest first, before it does. */
@Composable
private fun RewindPreview(undone: List<TimelineEntry>, onRewind: () -> Unit, onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        modifier = Modifier.wakesOnTouch().grouped(),
        title = { Text("Undo ${acts(undone.size)}?") },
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
        dismissButton = { TextAction("Cancel", onCancel) },
    )
}
