package orrery.app.ui.timeline

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CornerSize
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import orrery.app.SessionState
import orrery.app.ui.design.Chevron
import orrery.app.ui.design.Padded
import orrery.app.ui.design.PrimaryButton
import orrery.app.ui.design.SecondaryButton
import orrery.app.ui.design.TextAction
import orrery.app.ui.design.grouped
import orrery.app.ui.design.itemLine
import orrery.app.ui.design.rowHeight
import orrery.app.ui.design.sideMargin
import orrery.app.ui.design.tile
import orrery.app.wakesOnTouch
import orrery.game.log.Act
import orrery.game.log.TimelineEntry
import orrery.game.log.timeline

/** On each act of the list, so that a test can count them and reach one by its place. */
internal const val ACT = "act"

/**
 * Every live act by round, newest first. A tap opens an act where it stands, with the way back to it, unless the game is
 * read-only.
 */
@Composable
internal fun ActList(session: SessionState, onUndo: (steps: Int) -> Unit) {
    val entries = remember(session.log) { timeline(session.catalog, session.log.liveActs) }
    val rounds = remember(entries) { entries.groupBy { it.round } }
    // Both outlast what others do meanwhile: the act opened, and the rewind asked for.
    var open by remember(session.id) { mutableStateOf<Tapped?>(null) }
    var rewind by remember(session.id) { mutableStateOf<Asked?>(null) }
    val opened = entries.stillThere(open)
    BackHandler(enabled = opened != null) { open = null }
    LazyColumn(
        Modifier
            .padding(horizontal = sideMargin())
            .widthIn(max = 640.dp)
            .fillMaxSize()
            .grouped(),
        contentPadding = PaddingValues(vertical = 16.dp),
    ) {
        rounds.entries.forEachIndexed { index, (round, acts) ->
            item {
                Text(
                    "Round $round",
                    Modifier.padding(top = if (index == 0) 0.dp else 24.dp, bottom = 8.dp).semantics { heading() },
                    style = MaterialTheme.typography.titleLarge,
                )
            }
            itemsIndexed(acts) { place, act ->
                ActItem(
                    act,
                    first = place == 0,
                    last = place == acts.lastIndex,
                    open = act == opened,
                    // The latest act has nothing after it to take back.
                    onOpen = { open = entries.tapped(act).takeIf { act != opened } }
                        .takeIf { !session.readOnly && act.undoes > 0 },
                    onRewind = { rewind = Asked(entries.tapped(act), session.log.records.size) },
                )
            }
        }
    }
    val kept = entries.stillThere(rewind?.act)?.takeIf { it.undoes > 0 }
    // Somebody else has taken back the act that was asked about, so there is no question any more.
    LaunchedEffect(kept == null) { if (kept == null) rewind = null }
    val asked = rewind
    if (asked != null && kept != null) {
        RewindPreview(
            entries.take(kept.undoes),
            kept,
            movedOn = session.log.records.size != asked.records,
            // Read again on the tap: a second quick tap finds nothing left to do.
            onRewind = {
                if (rewind != null) {
                    rewind = null
                    onUndo(kept.undoes)
                }
            },
            onCancel = { rewind = null },
        )
    }
}

/** An act as it was tapped, by its [place] counted from the first one, which what is done later leaves alone. */
private data class Tapped(val place: Int, val act: Act)

/** The rewind asked for, with how many [records] the log had then. */
private data class Asked(val act: Tapped, val records: Int)

private fun List<TimelineEntry>.tapped(entry: TimelineEntry) = Tapped(lastIndex - entry.undoes, entry.act)

/** Null once the tapped act has been taken back. */
private fun List<TimelineEntry>.stillThere(tapped: Tapped?): TimelineEntry? =
    tapped?.let { getOrNull(lastIndex - it.place)?.takeIf { entry -> entry.act == it.act } }

/**
 * One act of a round, and under it what can be done with it when it is [open]. The round looks like a `Section`, but
 * each act draws its own part of the group's ground, so that only those in sight are composed.
 */
@Composable
private fun ActItem(
    act: TimelineEntry,
    first: Boolean,
    last: Boolean,
    open: Boolean,
    onOpen: (() -> Unit)?,
    onRewind: () -> Unit,
) {
    val shape = MaterialTheme.shapes.medium.let {
        val flat = CornerSize(0.dp)
        it.copy(
            topStart = if (first) it.topStart else flat,
            topEnd = if (first) it.topEnd else flat,
            bottomEnd = if (last) it.bottomEnd else flat,
            bottomStart = if (last) it.bottomStart else flat,
        )
    }
    Column(
        Modifier
            // The background shows between two rows.
            .padding(top = if (first) 0.dp else 1.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        val ground = when {
            onOpen == null -> Modifier
            open -> Modifier.tile(selected = true)
            else -> Modifier.background(MaterialTheme.colorScheme.surfaceContainer).outlined(itemLine(), shape, first)
        }
        ActRow(act, open, onOpen, ground)
        if (open) Opened(act, onRewind)
    }
}

/** Half of the stroke falls outside the [shape], where the group cuts it off. */
private fun Modifier.outlined(line: BorderStroke?, shape: Shape, first: Boolean): Modifier {
    if (line == null) return this
    return drawWithContent {
        drawContent()
        val stroke = 2 * line.width.toPx()
        // The row above has drawn the line between the two.
        val above = if (first) 0f else stroke
        val outline = shape.createOutline(Size(size.width, size.height + above), layoutDirection, this)
        translate(top = -above) { drawOutline(outline, line.brush, style = Stroke(stroke)) }
    }
}

/** Without an [onClick] the act only informs. */
@Composable
private fun ActRow(act: TimelineEntry, open: Boolean, onClick: (() -> Unit)?, ground: Modifier) {
    val tap = if (onClick == null) {
        Modifier.semantics(mergeDescendants = true) {}
    } else {
        // Not `selected`: every other act would be said to be "not selected".
        Modifier.clickable(role = Role.Button, onClick = onClick)
            .semantics { if (open) stateDescription = "Open" }
    }
    Row(
        Modifier
            .testTag(ACT)
            .fillMaxWidth()
            .heightIn(min = rowHeight())
            .then(ground)
            .then(tap)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        Text(act.text, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        // When it was done tells what happened while somebody was away.
        Text(timeOfDay(act.act.at), style = MaterialTheme.typography.bodyMedium)
        if (act.undoes == 0) {
            Text("Latest", style = MaterialTheme.typography.bodyMedium)
        } else if (onClick != null) {
            Chevron()
        }
    }
}

private val TIME_OF_DAY = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)

private fun timeOfDay(at: Long): String = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).format(TIME_OF_DAY)

/** What can be done with the act that was tapped. */
@Composable
private fun Opened(act: TimelineEntry, onRewind: () -> Unit) {
    val view = remember { BringIntoViewRequester() }
    // Under the last row in sight it would open out of sight.
    LaunchedEffect(Unit) { view.bringIntoView() }
    Box(Modifier.bringIntoViewRequester(view)) {
        Padded {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Text(
                    "Keeps this act, takes back ${acts(act.undoes)} after it",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyLarge,
                )
                SecondaryButton(
                    "Rewind to here",
                    onRewind,
                    Modifier.semantics { contentDescription = "Rewind to here: ${act.text}" },
                )
            }
        }
    }
}

private fun acts(count: Int) = if (count == 1) "1 act" else "$count acts"

/** Exactly what a rewind would withdraw, newest first, before it does. */
@Composable
private fun RewindPreview(
    undone: List<TimelineEntry>,
    kept: TimelineEntry,
    movedOn: Boolean,
    onRewind: () -> Unit,
    onCancel: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onCancel,
        modifier = Modifier.wakesOnTouch().grouped(),
        title = { Text("Undo ${acts(undone.size)}?") },
        text = {
            // Lazy: a rewind can take back hundreds of acts.
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // Above the list: a long one would push it out of sight.
                item {
                    Text(
                        "Redo brings them back one at a time, until something new is done.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                if (movedOn) {
                    item {
                        Text(
                            "The game has moved on since you asked. This is what would be undone now.",
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                }
                items(undone) { Text("Round ${it.round}: ${it.text}", style = MaterialTheme.typography.bodyLarge) }
                item { Text("Stays: ${kept.text}", style = MaterialTheme.typography.titleMedium) }
            }
        },
        confirmButton = { PrimaryButton("Rewind", onRewind) },
        dismissButton = { TextAction("Cancel", onCancel) },
    )
}
