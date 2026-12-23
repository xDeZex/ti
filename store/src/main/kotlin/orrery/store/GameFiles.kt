package orrery.store

import kotlin.random.Random
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okio.BufferedSource
import okio.FileHandle
import okio.FileSystem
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

/** One append-only file per game: a header line, then one line per record. Every function blocks. */
class GameFiles(private val fileSystem: FileSystem, private val directory: Path) {
    fun ids(): List<GameId> = fileSystem.listOrNull(directory).orEmpty()
        .filter { it.name.endsWith(SUFFIX) }
        .map { GameId(it.name.removeSuffix(SUFFIX)) }

    /** The whole file appears at once, so there is never a game without its first act. */
    fun create(id: GameId, first: Act) {
        val temporary = directory / "${id.value}.tmp"
        fileSystem.createDirectories(directory)
        fileSystem.delete(temporary)
        fileSystem.openReadWrite(temporary).use { file ->
            file.add(json.encodeToString(Header(SCHEMA, id)) + "\n" + first.toLine())
        }
        fileSystem.atomicMove(temporary, path(id))
    }

    /** Returns once the record is on the disk itself, so that a flat battery cannot take it back. */
    fun append(id: GameId, record: Record) {
        fileSystem.openReadWrite(path(id), mustExist = true).use { file ->
            file.dropTornLine()
            file.add(record.toLine())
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

@Serializable
private data class Header(@SerialName("schema") val schema: Int, @SerialName("gameId") val gameId: GameId)

private val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = false
    classDiscriminator = "t"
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
        } catch (_: SerializationException) {
            unreadable = index + 1
        }
        if (unreadable != null) break
    }
    if (lines.size == 1) unreadable = 1 // Not even a header.
    return SavedGame(id, GameLog(records), torn, unreadable)
}

private fun FileHandle.add(text: String) {
    appendingSink().buffer().use { it.writeUtf8(text) }
    flush()
}

private fun FileHandle.dropTornLine() {
    val last = ByteArray(1)
    var end = size()
    while (end > 0 && !(read(end - 1, last, 0, 1) == 1 && last[0] == '\n'.code.toByte())) end--
    if (end < size()) resize(end)
}
