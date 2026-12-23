package orrery.app.ui.archive

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import orrery.app.GameEntry
import orrery.app.LongerCopy
import orrery.app.ui.design.QuietButton
import orrery.app.ui.design.ScrollingPane
import orrery.app.ui.design.Window
import orrery.catalog.Catalog
import orrery.game.GameId
import orrery.game.log.GameState
import orrery.game.score.standings
import orrery.game.setup.nameOf
import orrery.store.ArchiveStatistics

/** [deleted] is the game that can be brought back, if any. [message] says how the last delete, export or import went, when there is something to say. */
@Composable
fun ArchiveScreen(
    games: List<GameEntry>,
    statistics: ArchiveStatistics?,
    catalog: Catalog,
    onOpen: (GameId) -> Unit,
    onDelete: (GameId) -> Unit,
    deleted: GameEntry?,
    onRestore: (GameId) -> Unit,
    onExport: (List<GameId>) -> Unit,
    onExportAll: () -> Unit,
    onImport: () -> Unit,
    longer: List<LongerCopy>,
    onReplace: (GameId) -> Unit,
    onKeep: (GameId) -> Unit,
    message: String?,
    onBack: () -> Unit,
) = Window {
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Box(Modifier.weight(1f)) {
            ScrollingPane { expanded ->
                val heading = @Composable {
                    QuietButton("Back", onBack)
                    Text("Archive", style = MaterialTheme.typography.displaySmall)
                    QuietButton("Import games", onImport)
                    if (games.any { it.game != null }) QuietButton("Export all games", onExportAll)
                    message?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
                    longer.forEach { Offer(it, onReplace, onKeep) }
                }
                val totals = @Composable { statistics?.let { StatisticsSection(it, catalog) } }
                if (expanded) {
                    Row(horizontalArrangement = Arrangement.spacedBy(48.dp)) {
                        Column(Modifier.weight(1f), Arrangement.spacedBy(16.dp)) {
                            heading()
                            totals()
                        }
                        Games(games, onOpen, onExport, onDelete, Modifier.weight(2f))
                    }
                } else {
                    heading()
                    Games(games, onOpen, onExport, onDelete)
                    totals()
                }
            }
        }
        // Below the list, not in it: it is in sight wherever the card that was deleted stood.
        deleted?.let { entry ->
            val what = listOfNotNull(entry.title(), entry.game?.standingsLine())
            QuietButton(
                "Undo: deleted ${what.joinToString(". ")}",
                { onRestore(entry.id) },
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
    }
}

/** The user decides; both sides are described, as the standings alone may not tell them apart. */
@Composable
private fun Offer(copy: LongerCopy, onReplace: (GameId) -> Unit, onKeep: (GameId) -> Unit) {
    Surface(
        Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(8.dp)) {
            Text("Longer copy in the file", style = MaterialTheme.typography.titleLarge)
            val here = copy.here.described()
            Text("Here: $here", style = MaterialTheme.typography.bodyLarge)
            Text("In the file: ${copy.inFile.described()}", style = MaterialTheme.typography.bodyLarge)
            QuietButton(
                "Replace with longer copy",
                { onReplace(copy.here.id) },
                Modifier.named("Replace with longer copy $here"),
            )
            QuietButton("Keep the game here", { onKeep(copy.here.id) }, Modifier.named("Keep $here"))
        }
    }
}

private fun GameEntry.described(): String =
    listOfNotNull(title(), game?.standingsLine(), lastPlayed?.let { "Last played ${time(it)}" }).joinToString(". ")

@Composable
private fun Games(
    games: List<GameEntry>,
    onOpen: (GameId) -> Unit,
    onExport: (List<GameId>) -> Unit,
    onDelete: (GameId) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier, Arrangement.spacedBy(8.dp)) {
        if (games.isEmpty()) Text("No saved games.", style = MaterialTheme.typography.bodyLarge)
        games.forEach { SavedGameCard(it, onOpen, onExport, onDelete) }
    }
}

@Composable
private fun SavedGameCard(
    entry: GameEntry,
    onOpen: (GameId) -> Unit,
    onExport: (List<GameId>) -> Unit,
    onDelete: (GameId) -> Unit,
) {
    val game = entry.game
    val title = entry.title()
    val standings = game?.standingsLine()
    val played = entry.lastPlayed?.let { "Last played ${time(it)}" }
    Surface(
        onClick = { onOpen(entry.id) },
        Modifier.fillMaxWidth(),
        enabled = game != null,
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            standings?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
            played?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            // Every card has these buttons, so they are told apart by what the card says.
            val card = listOfNotNull(title, standings, played).joinToString(". ")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QuietButton("Export", { onExport(listOf(entry.id)) }, Modifier.named("Export $card"))
                QuietButton("Delete", { onDelete(entry.id) }, Modifier.named("Delete $card"))
            }
        }
    }
}

private fun Modifier.named(name: String) = semantics { contentDescription = name }

private fun GameState.standingsLine(): String = standings().joinToString(", ") { "${it.seat.name} ${it.points}" }

/** A damaged game claims no winner: what was played after the damage is not known. */
private fun GameEntry.title(): String {
    val game = game ?: return "Unreadable game"
    return if (damaged) "Partly unreadable, round ${game.round.number}" else game.title()
}

private fun GameState.title(): String {
    val winner = score.winner ?: return "Round ${round.number}"
    return "Finished in round ${round.number}, ${nameOf(winner)} won"
}

private val TIME = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.ENGLISH)

private fun time(at: Long): String = TIME.format(Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()))
