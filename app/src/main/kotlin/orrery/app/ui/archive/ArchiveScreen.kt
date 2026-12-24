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
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import orrery.app.Archive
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
import orrery.app.ui.design.deaf
import orrery.app.ui.design.grouped
import orrery.app.ui.design.rememberGuard
import orrery.app.ui.design.sideMargin
import orrery.app.ui.design.tappable
import orrery.catalog.Catalog
import orrery.game.GameId

/** A column of text is no wider than this, however wide the window. */
private val TextWidth = 640.dp

@Composable
fun ArchiveScreen(archive: Archive, catalog: Catalog, onOpen: (GameId) -> Unit, onBack: () -> Unit) = Window {
    // A delete moves what stood below under the finger that asked for it.
    val moved = if (archive.games == null) false else rememberGuard(archive.deleted?.id)
    Column(Modifier.safeDrawingPadding().deaf(moved)) {
        TopBar("Archive", onBack)
        Box(Modifier.weight(1f)) {
            ScrollingPane { expanded ->
                // The files are rarely wanted, so they come last; what an import asks stands where it was tapped.
                val files = @Composable {
                    archive.longer.forEach { Offer(it, archive.replace, archive.keep) }
                    val exportable = archive.games.orEmpty().any { it.game != null }
                    Files(exportable, archive.message, archive.import, archive.exportAll)
                }
                val list = @Composable { archive.games?.let { Games(it, onOpen, archive.export, archive.delete) } }
                val totals = @Composable { archive.statistics?.let { StatisticsSection(it, catalog) } }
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
        archive.message?.let {
            Text(
                it,
                Modifier.padding(horizontal = sideMargin(), vertical = 8.dp),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        archive.deleted?.let { UndoDelete(it, archive.restore) }
    }
}

@Composable
private fun Files(exportable: Boolean, message: String?, onImport: () -> Unit, onExportAll: () -> Unit) =
    Section("Files") {
        val exportRow = remember { BringIntoViewRequester() }
        var exported by rememberSaveable { mutableStateOf(false) }
        // The message takes its room from below the list, which would cut off the row that was tapped.
        LaunchedEffect(message) {
            if (exported && message != null) {
                // The list is shorter only once the message has been laid out.
                withFrameNanos {}
                exportRow.bringIntoView()
            }
        }
        ListRow("Import games", {
            exported = false
            onImport()
        })
        if (exportable) {
            ListRow(
                "Export all games",
                {
                    exported = true
                    onExportAll()
                },
                Modifier.bringIntoViewRequester(exportRow),
            )
        }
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
    val what = listOfNotNull(entry.title(), entry.standings).joinToString(". ")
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

private fun GameEntry.title(): String = title { winner, round -> "Finished in round $round, $winner won" }

private fun GameEntry.described(): String = listOfNotNull(title(), standings, played).joinToString(". ")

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
    val open = { onOpen(entry.id) }
    ListRow(
        entry.title(),
        open.takeIf { entry.game != null },
        leading = entry.winner?.let { { SeatGlyph(it.color) } },
        support = listOfNotNull(entry.standings, entry.played).joinToString("\n").ifEmpty { null },
        trailing = {
            RowMenu(
                // Every row has the same menu, so they are told apart by what the row says.
                entry.described(),
                listOf(
                    MenuAct("Export", OrreryIcons.Export) { onExport(listOf(entry.id)) },
                    MenuAct("Delete", OrreryIcons.Delete) { onDelete(entry.id) },
                ),
            )
        },
    )
}

private fun Modifier.named(name: String) = semantics { contentDescription = name }
