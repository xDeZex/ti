package orrery.store

import okio.ByteString
import okio.FileSystem
import okio.IOException
import okio.Path
import orrery.game.GameId

/** How many trashed games stay: enough to take a slip back, few enough that they never add up. */
const val TRASHED_KEPT = 10

private const val TRASH_SUFFIX = ".trash"

/** The games taken out of [GameFiles.ids], each under its name with a number that says when. */
internal class Trash(fileSystem: FileSystem, private val directory: Path) : LogFiles(fileSystem, directory) {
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

    fun lastTrashed(): GameId? = restorable().firstOrNull()?.id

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
}
