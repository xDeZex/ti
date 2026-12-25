package orrery.store

import kotlin.random.Random
import okio.BufferedSink
import okio.BufferedSource
import okio.ByteString
import okio.ByteString.Companion.encodeUtf8
import okio.FileHandle
import okio.FileSystem
import okio.IOException
import okio.Path
import okio.buffer
import orrery.game.GameId
import orrery.game.log.Act
import orrery.game.log.GameLog
import orrery.game.log.Record

/**
 * What a game's file gave.
 *
 * @property torn the last record was cut off while it was written, and is dropped
 * @property unreadableLine the first line this app cannot read, counted from 1; [log] ends before it
 */
data class SavedGame(val id: GameId, val log: GameLog, val torn: Boolean, val unreadableLine: Int?) {
    /** Adding to the log would put new records behind ones that were not understood. */
    val readOnly: Boolean get() = unreadableLine != null
}

/** How the copy of a game in an imported file stands to the game here, when the two are not the same. */
enum class Difference {
    /** The copy holds all of the game here and more after it. */
    Longer,

    /** As [Longer], with lines this app cannot read: taking it would leave a game that cannot be played on. */
    LongerUnreadable,

    /** The game here holds all of the copy and more after it. */
    Shorter,

    /** The game here cannot be read to its end, and the copy can, with all that is still read here. */
    DamagedHere,

    /** Each holds something the other does not. */
    Diverged,

    /** The file of the game here cannot be read, so the two cannot be compared. */
    Unknown,
}

/** A game that is here and was left as it is, with the file's [copy] of it, as [GameFiles.replaceWithLonger] takes it. */
data class Differing(val id: GameId, val difference: Difference, val copy: ByteString)

/** What an import did: the games [added], and those left as they are though the file holds a [differing] version. */
data class Imported(val added: List<GameId>, val differing: List<Differing>)

/** An import did not do all of it: [imported] is what it did do, of [wanted] games that were new. */
class PartialImportException(val imported: Imported, val wanted: Int, cause: IOException) :
    IOException(cause.message, cause)

/**
 * An append failed and could not be undone: the file may or may not hold the record, so whoever shows the game has to
 * load it again before adding to it.
 */
class UncertainAppendException(cause: IOException) : IOException(cause.message, cause)

/** One append-only file per game: a header line, then one line per record. Every function blocks. */
class GameFiles(private val fileSystem: FileSystem, private val directory: Path) {
    private val files = LogFiles(fileSystem, directory)
    private val bin = Trash(fileSystem, directory)
    private val transfer = Transfer(fileSystem, directory)

    fun ids(): List<GameId> = fileSystem.listOrNull(directory).orEmpty()
        .filter { it.name.endsWith(SUFFIX) }
        .map { GameId(it.name.removeSuffix(SUFFIX)) }

    /** The whole file appears at once, so there is never a game without its first act. */
    fun create(id: GameId, first: Act) =
        write(id, (json.encodeToString(Header(SCHEMA, id)) + "\n" + first.toLine()).encodeUtf8())

    private fun write(id: GameId, content: ByteString) = files.write(id, content)

    /**
     * Takes the game out of [ids] until [restore] brings it back, also after the app was killed. One rename, so the
     * game is never half gone. An older trashed copy of this game goes for good only when the new one holds all of it;
     * a copy that differs stays beside it. Only the [TRASHED_KEPT] copies trashed last are kept. No fault when there
     * is no such game.
     *
     * @throws okio.IOException when the game cannot be moved; it is then where it was
     */
    fun trash(id: GameId) = bin.trash(id)

    /**
     * Brings back the latest trashed copy of this game that holds something the game here does not. When a game of
     * this id is here again, say from an import, that one is left as it is and the copy comes back as a game of its
     * own, under a new id. False when there is no such copy.
     *
     * @throws okio.IOException when the game cannot be moved or written
     */
    fun restore(id: GameId): Boolean = bin.restore(id)

    /** The game [restore] would bring back that was trashed last, null when there is none. */
    fun lastTrashed(): GameId? = bin.lastTrashed()

    /** [load] for the copy [restore] would bring back. @throws okio.IOException when there is none */
    fun loadTrashed(id: GameId): SavedGame = bin.loadTrashed(id)

    private fun wholeLines(file: Path): ByteString = files.wholeLines(file)

    /**
     * The files of [ids] one after the other, their bytes unchanged, so that lines this app cannot read survive. A
     * torn last line is left out, as loading drops it, or it would swallow the header that follows.
     *
     * @throws okio.IOException when a file cannot be read or does not begin with a header
     */
    fun export(ids: List<GameId>, sink: BufferedSink) = transfer.export(ids, sink)

    /**
     * Adds the games of an export that are not here; one that is here is left as it is. The whole of [source] is
     * checked first, so a file of another format adds nothing. A file that ends inside a line has been cut
     * off: the game it was cut in is not added without a whole record.
     *
     * @throws okio.IOException when [source] is not an export
     * @throws PartialImportException when a game cannot be saved, or one that is not here was cut off; those saved
     *   stay. A cut between two lines cannot be told.
     */
    fun import(source: BufferedSource): Imported = transfer.import(source)

    /**
     * Puts [copy] in the place of the game [id], in one rename. False, and nothing is changed, unless the copy still is
     * [Difference.Longer] than the game here. Whoever shows the game has to load it again.
     *
     * @throws okio.IOException when it cannot be saved; the game here is then as it was
     */
    fun replaceWithLonger(id: GameId, copy: ByteString): Boolean = transfer.replaceWithLonger(id, copy)

    /** [load] for a copy that is not a file of this device. */
    fun readCopy(id: GameId, copy: ByteString): SavedGame = files.readCopy(id, copy)

    /**
     * Returns the line it wrote once that is on the disk itself, so that a flat battery cannot take it back.
     *
     * @throws okio.IOException when it cannot be saved; the file then holds no more than before
     * @throws UncertainAppendException when it cannot be told whether the file holds it
     */
    fun append(id: GameId, record: Record): String {
        val line = record.toLine()
        addTo(id, line)
        return line.removeSuffix("\n")
    }

    /** [append] for lines of another device's copy, as they are and all or none. This app need not understand them. */
    fun append(id: GameId, lines: List<String>) = addTo(id, whole(lines))

    private fun addTo(id: GameId, text: String) {
        val file = fileSystem.openReadWrite(path(id), mustExist = true)
        try {
            file.dropTornLine()
            file.addOrNothing(text)
        } finally {
            // The flush has settled whether the record is saved; a failing close changes nothing about that.
            try {
                file.close()
            } catch (_: IOException) {
            }
        }
    }

    /**
     * The whole lines of the file as they are, the header first, each without its line break. Empty when there is no
     * such game. [id] may come from another device.
     *
     * @throws okio.IOException when it cannot be read, or not be passed on as text without changing it
     */
    fun lines(id: GameId): List<String> {
        if (!ID.matches(id.value)) throw IOException("The game is named in a way Orrery never does")
        if (!fileSystem.exists(path(id))) return emptyList()
        return wholeLines(path(id)).lines().map { line ->
            val text = line.utf8()
            if (text.encodeUtf8() != line) throw IOException("The file of game ${id.value} is damaged")
            text.removeSuffix("\n")
        }
    }

    /**
     * Saves the copy of a game from another device, whole or not at all.
     *
     * @throws okio.IOException when it cannot be saved, is not the game [id], shows nothing in this app, or when there
     *   already is such a game
     */
    fun create(id: GameId, lines: List<String>) {
        if (lines(id).isNotEmpty()) throw IOException("The game ${id.value} is here already")
        write(id, copyOf(id, lines))
    }

    private fun copyOf(id: GameId, lines: List<String>): ByteString {
        val content = whole(lines).encodeUtf8()
        if (content.lines().firstOrNull()?.header()?.gameId != id) throw IOException("That is not a game of Orrery")
        if (readCopy(id, content).log.liveActs.isEmpty()) throw IOException("This Orrery is too old for that game")
        return content
    }

    /**
     * Keeps the game [id], as it is on this device, as a game of its own beside it: all its lines, under the id that is
     * returned (see [isOwnVersion]). One that is kept already is not kept twice, so this can be done again after the
     * process died.
     *
     * @throws okio.IOException when it cannot be read or saved
     */
    fun keepOwnVersion(id: GameId): GameId {
        val content = wholeLines(path(id))
        if (content.lines().firstOrNull()?.header() == null) throw IOException("The file of ${id.value} is damaged")
        return ownVersions(id).first { own ->
            val named = content.named(own)
            if (fileSystem.exists(path(own))) {
                wholeLines(path(own)).startsWith(named)
            } else {
                write(own, named)
                true
            }
        }
    }

    private fun ownVersions(id: GameId): Sequence<GameId> = files.ownVersions(id)

    /**
     * Puts the [lines] of another device's copy in the place of the game [id], in one rename. What was there is gone:
     * see [keepOwnVersion].
     *
     * @throws okio.IOException as [create] does; the game here is then as it was
     */
    fun replace(id: GameId, lines: List<String>) = write(id, copyOf(id, lines))

    /** @throws okio.IOException when there is no such file */
    fun load(id: GameId): SavedGame = fileSystem.read(path(id)) { readGame(id) }

    private fun path(id: GameId) = files.path(id)
}

/** Sorts by age; the random part keeps games of two devices apart. */
fun newGameId(now: Long, random: Random): GameId =
    GameId("${now.toString(36).padStart(9, '0')}-${random.nextInt(36 * 36 * 36).toString(36).padStart(3, '0')}")

/** With a number behind it, at the end of an id. What [newGameId] makes has only three characters after its hyphen. */
internal const val OWN_VERSION = "-own"
private val OWN = Regex(".*$OWN_VERSION[0-9]+")

/** Whether the game is what a device had kept of its own of a shared game that went another way. */
val GameId.isOwnVersion: Boolean get() = OWN.matches(value)

/** The same for two copies whose [lines] are the same bytes. */
fun hashOf(lines: List<String>): String = whole(lines).encodeUtf8().sha256().hex()

internal const val LONGEST_ID = 64

/** What [newGameId] makes. An imported id becomes a file name, so nothing else is let through. */
internal val ID = Regex("[0-9a-z-]{1,$LONGEST_ID}")

internal fun FileHandle.add(content: ByteString) {
    appendingSink().buffer().use { it.write(content) }
    flush()
}

/** A line that failed to be written or flushed can still be in the file, though nobody will be told it was saved. */
private fun FileHandle.addOrNothing(text: String) {
    val size = size()
    try {
        add(text.encodeUtf8())
    } catch (failure: IOException) {
        try {
            resize(size)
            flush()
        } catch (e: IOException) {
            throw UncertainAppendException(failure).apply { addSuppressed(e) }
        }
        throw failure
    }
}

private fun FileHandle.dropTornLine() {
    val last = ByteArray(1)
    var end = size()
    while (end > 0 && !(read(end - 1, last, 0, 1) == 1 && last[0] == '\n'.code.toByte())) end--
    if (end < size()) resize(end)
}
