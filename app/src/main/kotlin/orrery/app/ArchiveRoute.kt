package orrery.app

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okio.Buffer
import okio.buffer
import okio.sink
import okio.source
import orrery.game.GameId

/** The saved games and what can be done with them. [message] says how the last of that went, when there is a say. */
class Archive(
    val games: List<GameEntry>,
    val message: String?,
    val delete: (GameId) -> Unit,
    val export: (List<GameId>) -> Unit,
    val import: () -> Unit,
)

/** Stands between the archive screen and what it cannot do itself: the files and the system's file picker. */
@Composable
fun ArchiveRoute(app: AppState, io: CoroutineDispatcher, content: @Composable (Archive) -> Unit) {
    val resolver = LocalContext.current.contentResolver
    val scope = rememberCoroutineScope()
    var changes by remember { mutableIntStateOf(0) }
    var message by remember { mutableStateOf<String?>(null) }
    // Saveable: Android may kill the app while the picker is in front of it.
    var exporting by rememberSaveable { mutableStateOf(listOf<String>()) }
    val games by produceState(emptyList<GameEntry>(), changes) { value = withContext(io) { app.savedGames() } }

    fun attempt(failed: String, work: suspend () -> String?) {
        scope.launch {
            message = try {
                work()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) { // A picked document belongs to another app, which may throw anything.
                "$failed: ${e.message ?: "the file cannot be used"}."
            }
            changes++
        }
    }

    fun pick(picker: () -> Unit) {
        message = null
        try {
            picker()
        } catch (_: ActivityNotFoundException) {
            message = "No app on this device can pick a file."
        }
    }

    val save = rememberLauncherForActivityResult(CreateDocument("application/octet-stream")) { document ->
        if (document != null) {
            attempt("Not exported") {
                withContext(io) {
                    // Gathered first, so that a game that cannot be exported leaves no half a document.
                    val export = Buffer().also { app.export(exporting.map(::GameId), it) }
                    checkNotNull(resolver.openOutputStream(document, "wt")) { "the file cannot be opened" }
                        .sink().buffer().use { it.writeAll(export) }
                }
                null
            }
        }
    }
    val open = rememberLauncherForActivityResult(OpenDocument()) { document ->
        if (document != null) {
            attempt("Not imported") {
                val added = withContext(io) {
                    checkNotNull(resolver.openInputStream(document)) { "the file cannot be opened" }
                        .source().buffer().use(app::import)
                }
                when (added.size) {
                    0 -> "Nothing new: these games are already here."
                    1 -> "1 game imported."
                    else -> "${added.size} games imported."
                }
            }
        }
    }

    content(
        Archive(
            games = games,
            message = message,
            delete = { id ->
                attempt("Not deleted") {
                    app.delete(id, io)
                    null
                }
            },
            export = { ids ->
                exporting = ids.map { it.value }
                pick { save.launch("games.orrery") }
            },
            import = { pick { open.launch(arrayOf("*/*")) } },
        ),
    )
}
