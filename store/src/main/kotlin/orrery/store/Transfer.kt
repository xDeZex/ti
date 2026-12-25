package orrery.store

import okio.Buffer
import okio.BufferedSink
import okio.BufferedSource
import okio.ByteString
import okio.FileSystem
import okio.IOException
import okio.Path
import orrery.game.GameId

/** Far above what an evening's games add up to, and far below what would exhaust a phone's memory. */
private const val LARGEST_EXPORT = 32L * 1024 * 1024
private const val LINE_BREAK_BYTE = '\n'.code.toByte()

/** Games leaving for a file of several, coming in from one, and a copy of one held against the game here. */
internal class Transfer(fileSystem: FileSystem, directory: Path) : LogFiles(fileSystem, directory) {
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

    fun replaceWithLonger(id: GameId, copy: ByteString): Boolean {
        if (difference(id, copy) != Difference.Longer) return false
        write(id, copy.wholeLines())
        return true
    }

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

    /** [next] when it holds all of [kept] and can be read to its end; else the first stays. */
    private fun longer(id: GameId, kept: ByteString, next: ByteString) =
        if (next.wholeLines().startsWith(kept.wholeLines()) && !readCopy(id, next).readOnly) next else kept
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
