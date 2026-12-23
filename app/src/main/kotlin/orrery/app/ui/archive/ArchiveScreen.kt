package orrery.app.ui.archive

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import orrery.app.GameEntry
import orrery.app.LongerCopy
import orrery.app.ui.design.ListRow
import orrery.app.ui.design.MenuAct
import orrery.app.ui.design.OrreryIcons
import orrery.app.ui.design.Padded
import orrery.app.ui.design.RowMenu
import orrery.app.ui.design.ScrollingPane
import orrery.app.ui.design.SeatGlyph
import orrery.app.ui.design.Section
import orrery.app.ui.design.TopBar
import orrery.app.ui.design.Window
import orrery.app.ui.design.grouped
import orrery.app.ui.design.sideMargin
import orrery.app.ui.design.tappable
import orrery.catalog.Catalog
import orrery.game.GameId
import orrery.game.Seat
import orrery.game.log.GameState
import orrery.game.score.standings
import orrery.game.setup.nameOf
import orrery.game.setup.seat
import orrery.store.ArchiveStatistics

/** A column of text is no wider than this, however wide the window. */
private val TextWidth = 640.dp

/**
 * [games] is null until the files have been read. [deleted] is the game that can be brought back, if any. [message]
 * says how the last delete, export or import went, when there is something to say.
 */
@Composable
fun ArchiveScreen(
    games: List<GameEntry>?,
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
    Column(Modifier.safeDrawingPadding()) {
        TopBar("Archive", onBack)
        Box(Modifier.weight(1f)) {
            ScrollingPane { expanded ->
                // The files are rarely wanted, so they come last; what an import asks stands where it was tapped.
                val files = @Composable {
                    longer.forEach { Offer(it, onReplace, onKeep) }
                    Files(games.orEmpty().any { it.game != null }, onImport, onExportAll)
                }
                val list = @Composable { games?.let { Games(it, onOpen, onExport, onDelete) } }
                val totals = @Composable { statistics?.let { StatisticsSection(it, catalog) } }
                if (expanded) {
                    Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                        Column(Modifier.weight(1f).widthIn(max = TextWidth), Arrangement.spacedBy(24.dp)) {
                            totals()
                            files()
                        }
                        Box(Modifier.weight(2f)) {
                            Box(Modifier.widthIn(max = TextWidth)) { list() }
                        }
                    }
                } else {
                    list()
                    totals()
                    files()
                }
            }
        }
        // Below the list, not in it: both are in sight wherever the row that was tapped stood.
        message?.let {
            Text(
                it,
                Modifier.padding(horizontal = sideMargin(), vertical = 8.dp),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        deleted?.let { UndoDelete(it, onRestore) }
    }
}

@Composable
private fun Files(exportable: Boolean, onImport: () -> Unit, onExportAll: () -> Unit) = Section("Files") {
    ListRow("Import games", onImport)
    if (exportable) ListRow("Export all games", onExportAll)
}

/** The user decides; both sides are described, as the standings alone may not tell them apart. */
@Composable
private fun Offer(copy: LongerCopy, onReplace: (GameId) -> Unit, onKeep: (GameId) -> Unit) =
    Section("Longer copy in the file") {
        val here = copy.here.described()
        Padded {
            Text("Here: $here", style = MaterialTheme.typography.bodyLarge)
            Text("In the file: ${copy.inFile.described()}", style = MaterialTheme.typography.bodyLarge)
        }
        ListRow(
            "Replace with longer copy",
            { onReplace(copy.here.id) },
            Modifier.named("Replace with longer copy $here"),
        )
        ListRow("Keep the game here", { onKeep(copy.here.id) }, Modifier.named("Keep $here"))
    }

/** The undo of a delete, in the look of the undo bar. */
@Composable
private fun UndoDelete(entry: GameEntry, onRestore: (GameId) -> Unit) {
    val what = listOfNotNull(entry.title(), entry.game?.standingsLine()).joinToString(". ")
    Row(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .grouped()
            .padding(horizontal = sideMargin() - 8.dp),
    ) {
        TextButton(
            { onRestore(entry.id) },
            Modifier.tappable(),
            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
            contentPadding = PaddingValues(horizontal = 8.dp),
        ) {
            Icon(OrreryIcons.Undo, contentDescription = null, Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                "Undo: deleted $what",
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleMedium,
            )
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
) = Section("Games") {
    if (games.isEmpty()) Padded { Text("No saved games.", style = MaterialTheme.typography.bodyLarge) }
    games.forEach { key(it.id) { SavedGame(it, onOpen, onExport, onDelete) } }
}

/** A game that cannot be read cannot be opened, but it can still be got rid of. */
@Composable
private fun SavedGame(
    entry: GameEntry,
    onOpen: (GameId) -> Unit,
    onExport: (List<GameId>) -> Unit,
    onDelete: (GameId) -> Unit,
) {
    val title = entry.title()
    val standings = entry.game?.standingsLine()
    val played = entry.lastPlayed?.let { "Last played ${time(it)}" }
    // Every row has the same menu, so they are told apart by what the row says.
    val row = listOfNotNull(title, standings, played).joinToString(". ")
    val open = { onOpen(entry.id) }
    ListRow(
        title,
        open.takeIf { entry.game != null },
        leading = entry.winner?.let { { SeatGlyph(it.color) } },
        support = listOfNotNull(standings, played).joinToString("\n").ifEmpty { null },
        trailing = {
            RowMenu(
                row,
                listOf(
                    MenuAct("Export", OrreryIcons.Export) { onExport(listOf(entry.id)) },
                    MenuAct("Delete", OrreryIcons.Delete) { onDelete(entry.id) },
                ),
            )
        },
    )
}

private fun Modifier.named(name: String) = semantics { contentDescription = name }

private fun GameState.standingsLine(): String = standings().joinToString(", ") { "${it.seat.name} ${it.points}" }

/** A damaged game claims no winner: what was played after the damage is not known. */
private val GameEntry.winner: Seat? get() = game?.takeIf { !damaged }?.let { it.score.winner?.let(it::seat) }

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
