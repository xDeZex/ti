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
import orrery.store.ArchiveStatistics
import orrery.store.Imported

/** The saved games and what can be done with them. [message] says how the last of that went, when there is a say. */
class Archive(
    val games: List<GameEntry>,
    /** Null until the files have been read. */
    val statistics: ArchiveStatistics?,
    val message: String?,
    /** The deleted game that [restore] brings back, if any; it is still so after a restart. */
    val deleted: GameEntry?,
    val delete: (GameId) -> Unit,
    val restore: (GameId) -> Unit,
    val export: (List<GameId>) -> Unit,
    /** Every game that can be read, into one file; the message says how many, and how many were left out. */
    val exportAll: () -> Unit,
    val import: () -> Unit,
)

/** What one reading of the files gave. */
private class Saved(
    val games: List<GameEntry> = emptyList(),
    val deleted: GameEntry? = null,
    val statistics: ArchiveStatistics? = null,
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
    // What to say once the file is written; only an export of all games has something to say.
    var exported by rememberSaveable { mutableStateOf<String?>(null) }
    val saved by produceState(Saved(), changes) {
        value = withContext(io) { Saved(app.savedGames(), app.lastDeleted(), app.statistics()) }
    }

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
                exported
            }
        }
    }
    val open = rememberLauncherForActivityResult(OpenDocument()) { document ->
        if (document != null) {
            attempt("Not imported") {
                val imported = withContext(io) {
                    checkNotNull(resolver.openInputStream(document)) { "the file cannot be opened" }
                        .source().buffer().use(app::import)
                }
                said(imported)
            }
        }
    }

    fun export(ids: List<GameId>, done: String?) {
        exporting = ids.map { it.value }
        exported = done
        pick { save.launch("games.orrery") }
    }

    content(
        Archive(
            games = saved.games,
            statistics = saved.statistics,
            message = message,
            deleted = saved.deleted,
            delete = { id ->
                attempt("Not deleted") {
                    app.delete(id, io)
                    null
                }
            },
            restore = { id ->
                attempt("Not restored") {
                    withContext(io) { app.restore(id) }
                    null
                }
            },
            export = { ids -> export(ids, done = null) },
            exportAll = {
                val (readable, damaged) = saved.games.partition { it.game != null }
                val leftOut = when (damaged.size) {
                    0 -> ""
                    1 -> " 1 unreadable game was left out."
                    else -> " ${damaged.size} unreadable games were left out."
                }
                val count = if (readable.size == 1) "1 game" else "${readable.size} games"
                export(readable.map { it.id }, "$count exported.$leftOut")
            },
            import = { pick { open.launch(arrayOf("*/*")) } },
        ),
    )
}

private fun said(imported: Imported): String {
    val added = when (val count = imported.added.size) {
        0 -> null
        1 -> "1 game imported."
        else -> "$count games imported."
    }
    val kept = when (val count = imported.differing.size) {
        0 -> null
        1 -> "1 game here differs from the file's version, which was not taken."
        else -> "$count games here differ from the file's versions, which were not taken."
    }
    return listOfNotNull(added, kept).joinToString(" ").ifEmpty { "Nothing new: these games are already here." }
}
