package orrery.store

import okio.ByteString.Companion.encodeUtf8
import okio.FileSystem
import okio.IOException
import okio.Path

/**
 * The battle being played out, as the app wrote it down; what stands in it is the app's affair. It is no saved game:
 * there is one at most, it goes when the battle is done, and a later version need not be able to read it.
 */
class BattleFile(private val fileSystem: FileSystem, private val path: Path) {
    /** Null when there is no battle, or its file cannot be read. */
    fun read(): String? = try {
        fileSystem.read(path) { readUtf8() }
    } catch (_: IOException) {
        null
    }

    /**
     * Puts [battle] in the place of the one before, in one step and on the disk itself.
     *
     * @throws okio.IOException when it cannot be saved; the file is then as it was
     */
    fun write(battle: String) {
        val directory = checkNotNull(path.parent) { "$path has no directory" }
        val temporary = directory / "${path.name}.tmp"
        fileSystem.createDirectories(directory)
        fileSystem.delete(temporary)
        fileSystem.openReadWrite(temporary).use { it.add(battle.encodeUtf8()) }
        fileSystem.atomicMove(temporary, path)
    }

    /** @throws okio.IOException when the file cannot be removed */
    fun clear() = fileSystem.delete(path)
}
