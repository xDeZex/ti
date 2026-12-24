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
import okio.ByteString
import okio.buffer
import okio.sink
import okio.source
import orrery.game.GameId
import orrery.store.ArchiveStatistics
import orrery.store.Difference
import orrery.store.Imported
import orrery.store.PartialImportException

/** The saved games and what can be done with them. [message] says how the last of that went, when there is a say. */
class Archive(
    /** Null until the files have been read. */
    val games: List<GameEntry>?,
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
    /** The games the last import found a longer copy of; each is taken only when the user says so. */
    val longer: List<LongerCopy>,
    val replace: (GameId) -> Unit,
    val keep: (GameId) -> Unit,
)

/** A game [here] and the longer copy of it that an imported file holds. */
class LongerCopy(val here: GameEntry, val inFile: GameEntry, val content: ByteString)

/** What one reading of the files gave. */
private class Saved(
    val games: List<GameEntry>? = null,
    val deleted: GameEntry? = null,
    val statistics: ArchiveStatistics? = null,
)

/**
 * Stands between the archive screen and what it cannot do itself: the files and the system's file picker.
 * [beforeDelete] makes the delete, or asks first and makes it on a yes.
 */
@Composable
fun ArchiveRoute(
    app: AppState,
    io: CoroutineDispatcher,
    beforeDelete: (GameId, delete: () -> Unit) -> Unit = { _, delete -> delete() },
    content: @Composable (Archive) -> Unit,
) {
    val resolver = LocalContext.current.contentResolver
    val scope = rememberCoroutineScope()
    var changes by remember { mutableIntStateOf(0) }
    var message by remember { mutableStateOf<String?>(null) }
    var longer by remember { mutableStateOf(listOf<LongerCopy>()) }
    // Saveable: Android may kill the app while the picker is in front of it.
    var exporting by rememberSaveable { mutableStateOf(listOf<String>()) }
    // What to say once the file is written; only an export of all games has something to say.
    var exported by rememberSaveable { mutableStateOf<String?>(null) }
    val saved by produceState(Saved(), changes) {
        value = withContext(io) {
            val games = app.savedGames()
            Saved(games, app.lastDeleted(), app.statistics(games))
        }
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
                val (said, offers) = withContext(io) {
                    var failure: PartialImportException? = null
                    val imported = try {
                        checkNotNull(resolver.openInputStream(document)) { "the file cannot be opened" }
                            .source().buffer().use(app::import)
                    } catch (e: PartialImportException) {
                        failure = e
                        e.imported
                    }
                    val offers = imported.differing.filter { it.difference == Difference.Longer }
                        .map { LongerCopy(app.savedGame(it.id), app.copyOf(it.id, it.copy), it.copy) }
                    val unreadable = imported.added.count { app.savedGame(it).damaged }
                    said(imported, unreadable, failure) to offers
                }
                longer = offers
                said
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
                beforeDelete(id) {
                    longer = longer.filter { it.here.id != id }
                    attempt("Not deleted") {
                        app.delete(id, io)
                        null
                    }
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
                val (readable, damaged) = saved.games.orEmpty().partition { it.game != null }
                val leftOut = when (damaged.size) {
                    0 -> ""
                    1 -> " 1 unreadable game was left out."
                    else -> " ${damaged.size} unreadable games were left out."
                }
                val count = if (readable.size == 1) "1 game" else "${readable.size} games"
                export(readable.map { it.id }, "$count exported.$leftOut")
            },
            import = { pick { open.launch(arrayOf("*/*")) } },
            longer = longer,
            replace = { id ->
                longer.find { it.here.id == id }?.let { offer ->
                    attempt("Not replaced") {
                        val replaced = app.replaceWithLonger(id, offer.content)
                        longer = longer - offer
                        if (replaced) {
                            "Replaced with the longer copy."
                        } else {
                            "Not replaced: the game here has changed since the import."
                        }
                    }
                }
            },
            keep = { id ->
                message = null
                longer = longer.filter { it.here.id != id }
            },
        ),
    )
}

private fun said(imported: Imported, unreadable: Int, failure: PartialImportException?): String {
    val count = imported.added.size
    val added = when {
        failure != null -> {
            val done = if (count == 0) {
                "Nothing was imported: it"
            } else {
                "$count of ${failure.wanted} games imported, then it"
            }
            "$done failed: ${failure.message ?: "the file cannot be written"}."
        }

        count == 0 -> null

        count == 1 -> "1 game imported."

        else -> "$count games imported."
    }
    // The bytes are kept as they came, so a newer Orrery can still read them.
    val damaged = when (unreadable) {
        0 -> null
        1 -> "1 imported game cannot be read to the end, perhaps because a newer Orrery wrote it."
        else -> "$unreadable imported games cannot be read to the end, perhaps because a newer Orrery wrote them."
    }
    val kept = imported.differing.groupingBy { it.difference }.eachCount()
        .toSortedMap()
        .map { (difference, games) -> difference.said(games) }
    return (listOfNotNull(added, damaged) + kept).joinToString(" ").ifEmpty {
        "Nothing new: these games are already here."
    }
}

private fun Difference.said(games: Int): String {
    val one = games == 1
    val count = if (one) "1 game" else "$games games"
    return when (this) {
        Difference.Longer -> "The file has a longer copy of $count."

        Difference.LongerUnreadable ->
            "The file has a longer copy of $count that this Orrery cannot read, perhaps because a newer one wrote " +
                "it. Nothing here was changed for ${if (one) "it" else "them"}."

        Difference.Shorter ->
            "$count ${if (one) "is" else "are"} further along here than in the file and " +
                "${if (one) "was left as it is" else "were left as they are"}."

        Difference.DamagedHere ->
            "$count here cannot be read to the end, but the file's ${if (one) "copy" else "copies"} can. Delete " +
                "${if (one) "it" else "them"} here and import again to take the ${if (one) "copy" else "copies"}."

        Difference.Diverged ->
            "$count went another way here than in the file; the ${if (one) "one" else "ones"} here " +
                "${if (one) "was" else "were"} kept."

        Difference.Unknown -> "$count here cannot be read, so the file's copy was not taken."
    }
}
