package orrery.store

import okio.Buffer
import okio.ByteString
import okio.FileSystem
import okio.Path
import orrery.game.GameId

internal const val SUFFIX = ".jsonl"

/** The files of the games in [directory], one per game. */
internal open class LogFiles(protected val fileSystem: FileSystem, private val directory: Path) {
    fun path(id: GameId) = directory / "${id.value}$SUFFIX"

    fun write(id: GameId, content: ByteString) = fileSystem.replace(path(id), content, temporary = "${id.value}.tmp")

    /** The file without a torn last line. */
    fun wholeLines(file: Path): ByteString = fileSystem.read(file) { readByteString() }.wholeLines()

    fun readCopy(id: GameId, copy: ByteString): SavedGame = Buffer().write(copy).readGame(id)

    /** The ids a version of one's own of the game [id] can have, in the order they are taken. */
    fun ownVersions(id: GameId): Sequence<GameId> {
        val stem = id.value.take(LONGEST_ID - 12)
        return generateSequence(1) { it + 1 }.map { GameId("$stem$OWN_VERSION$it") }
    }
}
