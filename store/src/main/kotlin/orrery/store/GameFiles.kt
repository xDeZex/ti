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
import okio.ByteString.Companion.toByteString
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
    fun ids(): List<GameId> = fileSystem.listOrNull(directory).orEmpty()
        .filter { it.name.endsWith(SUFFIX) }
        .map { GameId(it.name.removeSuffix(SUFFIX)) }

    /** The whole file appears at once, so there is never a game without its first act. */
    fun create(id: GameId, first: Act) =
        write(id, (json.encodeToString(Header(SCHEMA, id)) + "\n" + first.toLine()).encodeUtf8())

    private fun write(id: GameId, content: ByteString) =
        fileSystem.replace(path(id), content, temporary = "${id.value}.tmp")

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
        val others = if (id.isOwnVersion) {
            ownVersions(GameId(id.value.substringBeforeLast(OWN_VERSION)))
        } else {
            generateSequence(2) { it + 1 }.map { GameId("${id.value.take(LONGEST_ID - 8)}-$it") }
        }
        val free = others.first { !fileSystem.exists(path(it)) }
        write(free, fileSystem.read(copy.path) { readByteString() }.named(free))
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
     * checked first, so a file of another format adds nothing. A file that ends inside a line has been cut
     * off: the game it was cut in is not added without a whole record.
     *
     * @throws okio.IOException when [source] is not an export
     * @throws PartialImportException when a game cannot be saved, or one that is not here was cut off; those saved
     *   stay. A cut between two lines cannot be told.
     */
    fun import(source: BufferedSource): Imported {
        val export = source.readExport()
        val logs = split(export)
        // An export ends with a line break, so one that does not has lost the rest of its last game.
        val cut = logs.last().first.takeIf { export[export.size - 1] != LINE_BREAK_BYTE }
        val (here, new) = logs
            .groupBy({ it.first }, { it.second })
            .map { (id, copies) -> id to copies.reduce { kept, next -> longer(id, kept, next) } }
            .partition { fileSystem.exists(path(it.first)) }
        val differing = here.mapNotNull { (id, copy) -> difference(id, copy)?.let { Differing(id, it, copy) } }
        val added = mutableListOf<GameId>()
        for ((id, content) in new) {
            if (id == cut && content.wholeLines().lines().size < 2) continue
            try {
                write(id, content)
            } catch (e: IOException) {
                throw PartialImportException(Imported(added, differing), new.size, e)
            }
            added += id
        }
        if (new.any { it.first == cut }) {
            val cause = IOException("The file is cut off, so what it held last is missing")
            throw PartialImportException(Imported(added, differing), new.size, cause)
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
            repairs(id, there, here) -> Difference.DamagedHere
            here.startsWith(there) -> Difference.Shorter
            !there.startsWith(here) -> Difference.Diverged
            readCopy(id, there).readOnly -> Difference.LongerUnreadable
            else -> Difference.Longer
        }
    }

    /** Whether [copy] reads to its end where [here] does not, and holds every record that is read of [here]. */
    private fun repairs(id: GameId, copy: ByteString, here: ByteString): Boolean {
        val damaged = readCopy(id, here)
        if (!damaged.readOnly) return false
        val whole = readCopy(id, copy)
        return !whole.readOnly && whole.log.records.take(damaged.log.records.size) == damaged.log.records
    }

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

    /** [next] when it holds all of [kept] and can be read to its end; else the first stays. */
    private fun longer(id: GameId, kept: ByteString, next: ByteString) =
        if (next.wholeLines().startsWith(kept.wholeLines()) && !readCopy(id, next).readOnly) next else kept

    /** The ids a version of one's own of the game [id] can have, in the order they are taken. */
    private fun ownVersions(id: GameId): Sequence<GameId> {
        val stem = id.value.take(LONGEST_ID - 12)
        return generateSequence(1) { it + 1 }.map { GameId("$stem$OWN_VERSION$it") }
    }

    /**
     * Puts the [lines] of another device's copy in the place of the game [id], in one rename. What was there is gone:
     * see [keepOwnVersion].
     *
     * @throws okio.IOException as [create] does; the game here is then as it was
     */
    fun replace(id: GameId, lines: List<String>) = write(id, copyOf(id, lines))

    /** @throws okio.IOException when there is no such file */
    fun load(id: GameId): SavedGame = fileSystem.read(path(id)) { readGame(id) }

    private fun path(id: GameId) = directory / "${id.value}$SUFFIX"
}

/** Sorts by age; the random part keeps games of two devices apart. */
fun newGameId(now: Long, random: Random): GameId =
    GameId("${now.toString(36).padStart(9, '0')}-${random.nextInt(36 * 36 * 36).toString(36).padStart(3, '0')}")

/** With a number behind it, at the end of an id. What [newGameId] makes has only three characters after its hyphen. */
private const val OWN_VERSION = "-own"
private val OWN = Regex(".*$OWN_VERSION[0-9]+")

/** Whether the game is what a device had kept of its own of a shared game that went another way. */
val GameId.isOwnVersion: Boolean get() = OWN.matches(value)

/** The same for two copies whose [lines] are the same bytes. */
fun hashOf(lines: List<String>): String = whole(lines).encodeUtf8().sha256().hex()

/** What a line says that is not the header; null when this app cannot read it. */
fun readRecord(line: String): Record? = try {
    json.decodeFromString<Record>(line)
} catch (_: IllegalArgumentException) { // SerializationException, and whatever else a bad line makes
    null
}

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

private fun whole(lines: List<String>): String = lines.joinToString("") { "$it\n" }

private fun ByteString.wholeLines(): ByteString = substring(0, lastIndexOf(LINE_BREAK) + 1)

/** Each with its line break; what follows the last one is a line too. */
private fun ByteString.lines(): List<ByteString> {
    // A large file is read as segments, and every indexOf on those would copy all of it first.
    val flat = toByteArray().toByteString()
    val lines = mutableListOf<ByteString>()
    var start = 0
    while (start < size) {
        val end = flat.indexOf(LINE_BREAK, start).let { if (it < 0) size else it + 1 }
        lines += flat.substring(start, end)
        start = end
    }
    return lines
}

/** The same game under another [id], which stands in its first line. That has to be a header. */
private fun ByteString.named(id: GameId): ByteString {
    val first = lines().first()
    val header = json.encodeToString(Header(checkNotNull(first.header()).schema, id)) + "\n"
    return Buffer().writeUtf8(header).write(substring(first.size)).readByteString()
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
