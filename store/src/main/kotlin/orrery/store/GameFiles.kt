package orrery.store

import kotlin.random.Random
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okio.Buffer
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

    /** Each holds something the other does not. */
    Diverged,

    /** The file of the game here cannot be read, so the two cannot be compared. */
    Unknown,
}

/** A game that is here and was left as it is, with the file's [copy] of it, as [GameFiles.replaceWithLonger] takes it. */
data class Differing(val id: GameId, val difference: Difference, val copy: ByteString)

/** What an import did: the games [added], and those left as they are though the file holds a [differing] version. */
data class Imported(val added: List<GameId>, val differing: List<Differing>)

/** An import failed after it began to write: [imported] is what it did do, of [wanted] games that were new. */
class PartialImportException(val imported: Imported, val wanted: Int, cause: IOException) :
    IOException(cause.message, cause)

/**
 * An append failed and could not be undone: the file may or may not hold the record, so whoever shows the game has to
 * load it again before adding to it.
 */
class UncertainAppendException(cause: IOException) : IOException(cause.message, cause)

/** One append-only file per game: a header line, then one line per record. Every function blocks. */
class GameFiles(private val fileSystem: FileSystem, private val directory: Path) {
    fun ids(): List<GameId> = fileSystem.listOrNull(directory).orEmpty()
        .filter { it.name.endsWith(SUFFIX) }
        .map { GameId(it.name.removeSuffix(SUFFIX)) }

    /** The whole file appears at once, so there is never a game without its first act. */
    fun create(id: GameId, first: Act) =
        write(id, (json.encodeToString(Header(SCHEMA, id)) + "\n" + first.toLine()).encodeUtf8())

    private fun write(id: GameId, content: ByteString) {
        val temporary = directory / "${id.value}.tmp"
        fileSystem.createDirectories(directory)
        fileSystem.delete(temporary)
        fileSystem.openReadWrite(temporary).use { it.add(content) }
        fileSystem.atomicMove(temporary, path(id))
    }

    /** For good, see [trash] for what can be taken back. No fault when there is no such game. */
    fun delete(id: GameId) = fileSystem.delete(path(id))

    /**
     * Takes the game out of [ids] until [restore] brings it back, also after the app was killed. One rename, so the
     * game is never half gone. An older trashed copy of this game goes for good only when the new one holds all of it;
     * a copy that differs stays beside it. Only the [TRASHED_KEPT] copies trashed last are kept. No fault when there
     * is no such game.
     *
     * @throws okio.IOException when the game cannot be moved; it is then where it was
     */
    fun trash(id: GameId) {
        if (!fileSystem.exists(path(id))) return
        val number = (trashed().firstOrNull()?.number ?: 0) + 1
        val added = directory / "${id.value}.$number$TRASH_SUFFIX"
        fileSystem.atomicMove(path(id), added)
        val all = trashed()
        val kept = all.filterNot { it.id == id && it.path != added && holds(added, it.path) }
        val stale = all - kept.take(TRASHED_KEPT).toSet()
        // The game is trashed by now; what cannot be cleared away waits for the next time.
        for (old in stale) {
            try {
                fileSystem.delete(old.path)
            } catch (_: IOException) {
            }
        }
    }

    /**
     * Brings back the latest trashed copy of this game that holds something the game here does not. When a game of
     * this id is here again, say from an import, that one is left as it is and the copy comes back as a game of its
     * own, under a new id. False when there is no such copy.
     *
     * @throws okio.IOException when the game cannot be moved or written
     */
    fun restore(id: GameId): Boolean {
        val copy = restorable().firstOrNull { it.id == id } ?: return false
        if (!fileSystem.exists(path(id))) {
            fileSystem.atomicMove(copy.path, path(id))
            return true
        }
        val content = fileSystem.read(copy.path) { readByteString() }
        val first = content.lines().first()
        val header = checkNotNull(first.header())
        val free = generateSequence(2) { it + 1 }
            .map { GameId("${id.value.take(LONGEST_ID - 8)}-$it") }
            .first { !fileSystem.exists(path(it)) }
        val renamed = json.encodeToString(Header(header.schema, free)) + "\n"
        write(free, Buffer().writeUtf8(renamed).write(content.substring(first.size)).readByteString())
        // Should this fail, the copy is offered once more, which loses nothing.
        fileSystem.delete(copy.path)
        return true
    }

    /** The game [restore] would bring back that was trashed last, null when there is none. */
    fun lastTrashed(): GameId? = restorable().firstOrNull()?.id

    /** [load] for the copy [restore] would bring back. @throws okio.IOException when there is none */
    fun loadTrashed(id: GameId): SavedGame {
        val copy = restorable().firstOrNull { it.id == id } ?: throw IOException("no trashed game ${id.value}")
        return fileSystem.read(copy.path) { readGame(id) }
    }

    /** Latest first. A copy beside a game of its id needs a header, to be given another id. */
    private fun restorable(): Sequence<Trashed> = trashed().asSequence().filter { copy ->
        val here = path(copy.id)
        !fileSystem.exists(here) || (!holds(here, copy.path) && hasHeader(copy.path))
    }

    /** Whether [file] has every whole line of [other] at its start. False when either cannot be read. */
    private fun holds(file: Path, other: Path): Boolean = try {
        wholeLines(file).startsWith(wholeLines(other))
    } catch (_: IOException) {
        false
    }

    private fun hasHeader(file: Path): Boolean = try {
        wholeLines(file).lines().firstOrNull()?.header() != null
    } catch (_: IOException) {
        false
    }

    /** The file without a torn last line. */
    private fun wholeLines(file: Path): ByteString = fileSystem.read(file) { readByteString() }.wholeLines()

    private class Trashed(val id: GameId, val number: Long, val path: Path)

    /** Latest first. */
    private fun trashed(): List<Trashed> = fileSystem.listOrNull(directory).orEmpty()
        .filter { it.name.endsWith(TRASH_SUFFIX) }
        .mapNotNull { file ->
            val name = file.name.removeSuffix(TRASH_SUFFIX)
            val number = name.substringAfterLast('.').toLongOrNull() ?: return@mapNotNull null
            Trashed(GameId(name.substringBeforeLast('.')), number, file)
        }
        .sortedByDescending { it.number }

    /**
     * The files of [ids] one after the other, their bytes unchanged, so that lines this app cannot read survive. A
     * torn last line is left out, as loading drops it, or it would swallow the header that follows.
     *
     * @throws okio.IOException when a file cannot be read or does not begin with a header
     */
    fun export(ids: List<GameId>, sink: BufferedSink) {
        for (id in ids) {
            val whole = wholeLines(path(id))
            if (whole.lines().firstOrNull()?.header() == null) {
                throw IOException("The file of game ${id.value} is damaged and cannot be exported")
            }
            sink.write(whole)
        }
        sink.flush()
    }

    /**
     * Adds the games of an export that are not here; one that is here is left as it is. The whole of [source] is
     * checked first, so a file of another format adds nothing.
     *
     * @throws okio.IOException when [source] is not an export
     * @throws PartialImportException when a game cannot be saved; those saved before it stay
     */
    fun import(source: BufferedSource): Imported {
        val (here, new) = split(source.readExport())
            .distinctBy { it.first }
            .partition { fileSystem.exists(path(it.first)) }
        val differing = here.mapNotNull { (id, copy) -> difference(id, copy)?.let { Differing(id, it, copy) } }
        val added = mutableListOf<GameId>()
        for ((id, content) in new) {
            try {
                write(id, content)
            } catch (e: IOException) {
                throw PartialImportException(Imported(added, differing), new.size, e)
            }
            added += id
        }
        return Imported(added, differing)
    }

    /**
     * Puts [copy] in the place of the game [id], in one rename. False, and nothing is changed, unless the copy still is
     * [Difference.Longer] than the game here. Whoever shows the game has to load it again.
     *
     * @throws okio.IOException when it cannot be saved; the game here is then as it was
     */
    fun replaceWithLonger(id: GameId, copy: ByteString): Boolean {
        if (difference(id, copy) != Difference.Longer) return false
        write(id, copy.wholeLines())
        return true
    }

    /** [load] for a copy that is not a file of this device. */
    fun readCopy(id: GameId, copy: ByteString): SavedGame = Buffer().write(copy).readGame(id)

    /** Null when the copy is the game here. Lines are compared, so a torn last line counts on neither side. */
    private fun difference(id: GameId, copy: ByteString): Difference? {
        val here = try {
            wholeLines(path(id))
        } catch (_: IOException) {
            return Difference.Unknown
        }
        val there = copy.wholeLines()
        return when {
            there == here -> null
            here.startsWith(there) -> Difference.Shorter
            !there.startsWith(here) -> Difference.Diverged
            readCopy(id, there).readOnly -> Difference.LongerUnreadable
            else -> Difference.Longer
        }
    }

    /**
     * Returns once the record is on the disk itself, so that a flat battery cannot take it back.
     *
     * @throws okio.IOException when it cannot be saved; the file then holds no more than before
     * @throws UncertainAppendException when it cannot be told whether the file holds it
     */
    fun append(id: GameId, record: Record) {
        val file = fileSystem.openReadWrite(path(id), mustExist = true)
        try {
            file.dropTornLine()
            file.addOrNothing(record.toLine())
        } finally {
            // The flush has settled whether the record is saved; a failing close changes nothing about that.
            try {
                file.close()
            } catch (_: IOException) {
            }
        }
    }

    /** @throws okio.IOException when there is no such file */
    fun load(id: GameId): SavedGame = fileSystem.read(path(id)) { readGame(id) }

    private fun path(id: GameId) = directory / "${id.value}$SUFFIX"
}

/** Sorts by age; the random part keeps games of two devices apart. */
fun newGameId(now: Long, random: Random): GameId =
    GameId("${now.toString(36).padStart(9, '0')}-${random.nextInt(36 * 36 * 36).toString(36).padStart(3, '0')}")

/** How many trashed games stay: enough to take a slip back, few enough that they never add up. */
const val TRASHED_KEPT = 10

private const val SUFFIX = ".jsonl"
private const val TRASH_SUFFIX = ".trash"
private const val SCHEMA = 1

/** Far above what an evening's games add up to, and far below what would exhaust a phone's memory. */
private const val LARGEST_EXPORT = 32L * 1024 * 1024
private const val LINE_BREAK_BYTE = '\n'.code.toByte()
private val LINE_BREAK = "\n".encodeUtf8()

private const val LONGEST_ID = 64

/** What [newGameId] makes. An imported id becomes a file name, so nothing else is let through. */
private val ID = Regex("[0-9a-z-]{1,$LONGEST_ID}")

@Serializable
private data class Header(@SerialName("schema") val schema: Int, @SerialName("gameId") val gameId: GameId)

/** Strict: a field this app does not know would be lost from the state, so its line counts as unreadable. */
private val json = Json {
    encodeDefaults = false
    classDiscriminator = "t"
}

/** For telling where the next log of an export begins, also one that a newer app has added to. */
private val lenient = Json { ignoreUnknownKeys = true }

private fun ByteString.wholeLines(): ByteString = substring(0, lastIndexOf(LINE_BREAK) + 1)

/** Each with its line break; what follows the last one is a line too. */
private fun ByteString.lines(): List<ByteString> {
    val lines = mutableListOf<ByteString>()
    var start = 0
    while (start < size) {
        val end = indexOf(LINE_BREAK, start).let { if (it < 0) size else it + 1 }
        lines += substring(start, end)
        start = end
    }
    return lines
}

/** Null when this line is no header: a record has neither of its two fields. */
private fun ByteString.header(): Header? = try {
    lenient.decodeFromString<Header>(utf8())
} catch (_: IllegalArgumentException) {
    null
}

private fun BufferedSource.readExport(): ByteString {
    if (request(LARGEST_EXPORT + 1)) throw IOException("The file is too large to be Orrery games")
    return readByteString()
}

/** The logs of an export, each under the id of its header. */
private fun split(export: ByteString): List<Pair<GameId, ByteString>> {
    val logs = mutableListOf<Pair<GameId, Buffer>>()
    for (line in export.lines()) {
        val header = line.header()?.takeIf { line[line.size - 1] == LINE_BREAK_BYTE }
        if (header != null) {
            if (!ID.matches(header.gameId.value)) throw IOException("The file names a game in a way Orrery never does")
            logs += header.gameId to Buffer()
        }
        val log = logs.lastOrNull() ?: throw IOException("This is not a file of Orrery games")
        log.second.write(line)
    }
    if (logs.isEmpty()) throw IOException("This is not a file of Orrery games")
    return logs.map { (id, content) -> id to content.readByteString() }
}

private fun Record.toLine() = json.encodeToString(Record.serializer(), this) + "\n"

private fun BufferedSource.readGame(id: GameId): SavedGame {
    // A line counts once its line break is there: that is written last.
    val lines = readUtf8().split('\n')
    val torn = lines.last().isNotEmpty()
    val records = mutableListOf<Record>()
    var unreadable: Int? = null
    for ((index, line) in lines.dropLast(1).withIndex()) {
        try {
            if (index == 0) {
                if (json.decodeFromString<Header>(line).schema > SCHEMA) unreadable = 1
            } else {
                records += json.decodeFromString<Record>(line)
            }
        } catch (_: IllegalArgumentException) { // SerializationException, and whatever else a bad line makes
            unreadable = index + 1
        }
        if (unreadable != null) break
    }
    if (lines.size == 1) unreadable = 1 // Not even a header.
    return SavedGame(id, GameLog(records), torn, unreadable)
}

private fun FileHandle.add(content: ByteString) {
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
