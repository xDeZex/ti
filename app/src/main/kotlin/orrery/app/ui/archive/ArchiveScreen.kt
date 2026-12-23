package orrery.app.ui.archive

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import orrery.app.GameEntry
import orrery.app.ui.design.Page
import orrery.app.ui.design.QuietButton
import orrery.game.GameId

/** [message] says how the last delete, export or import went, when there is something to say. */
@Composable
fun ArchiveScreen(
    games: List<GameEntry>,
    onOpen: (GameId) -> Unit,
    onDelete: (GameId) -> Unit,
    onExport: (List<GameId>) -> Unit,
    onImport: () -> Unit,
    message: String?,
    onBack: () -> Unit,
) = Page {
    QuietButton("Back", onBack)
    Text("Archive", style = MaterialTheme.typography.displaySmall)
    message?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
    Text("Finished games and statistics will be here.", style = MaterialTheme.typography.bodyLarge)
}
