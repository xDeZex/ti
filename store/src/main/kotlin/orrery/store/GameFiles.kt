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

    /** No fault when there is no such game. */
    fun delete(id: GameId) = fileSystem.delete(path(id))

    /**
     * The files of [ids] one after the other, their bytes unchanged, so that lines this app cannot read survive. A
     * torn last line is left out, as loading drops it, or it would swallow the header that follows.
     *
     * @throws okio.IOException when a file cannot be read or does not begin with a header
     */
    fun export(ids: List<GameId>, sink: BufferedSink) {
        for (id in ids) {
            val bytes = fileSystem.read(path(id)) { readByteString() }
            val whole = bytes.substring(0, bytes.lastIndexOf(LINE_BREAK) + 1)
            if (whole.lines().firstOrNull()?.header() == null) {
                throw IOException("The file of game ${id.value} is damaged and cannot be exported")
            }
            sink.write(whole)
        }
        sink.flush()
    }

    /**
     * Adds the games of an export and answers with the new ones; one that is already here is left as it is. The whole
     * of [source] is checked first, so a file of another format adds nothing.
     *
     * @throws okio.IOException when [source] is not an export or a game cannot be saved
     */
    fun import(source: BufferedSource): List<GameId> = split(source.readExport())
        .distinctBy { it.first }
        .filterNot { fileSystem.exists(path(it.first)) }
        .map { (id, content) -> id.also { write(it, content) } }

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

private const val SUFFIX = ".jsonl"
private const val SCHEMA = 1

/** Far above what an evening's games add up to, and far below what would exhaust a phone's memory. */
private const val LARGEST_EXPORT = 32L * 1024 * 1024
private const val LINE_BREAK_BYTE = '\n'.code.toByte()
private val LINE_BREAK = "\n".encodeUtf8()

/** What [newGameId] makes. An imported id becomes a file name, so nothing else is let through. */
private val ID = Regex("[0-9a-z-]{1,64}")

@Serializable
private data class Header(@SerialName("schema") val schema: Int, @SerialName("gameId") val gameId: GameId)

/** Strict: a field this app does not know would be lost from the state, so its line counts as unreadable. */
private val json = Json {
    encodeDefaults = false
    classDiscriminator = "t"
}

/** For telling where the next log of an export begins, also one that a newer app has added to. */
private val lenient = Json { ignoreUnknownKeys = true }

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
