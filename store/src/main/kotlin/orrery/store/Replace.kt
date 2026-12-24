package orrery.store

import okio.ByteString.Companion.encodeUtf8
import okio.FileSystem
import okio.Path

/**
 * Puts [text] in the place of what [path] held, in one step and on the disk itself.
 *
 * @throws okio.IOException when it cannot be saved; the file is then as it was
 */
internal fun FileSystem.replace(path: Path, text: String) {
    val directory = checkNotNull(path.parent) { "$path has no directory" }
    val temporary = directory / "${path.name}.tmp"
    createDirectories(directory)
    delete(temporary)
    openReadWrite(temporary).use { it.add(text.encodeUtf8()) }
    atomicMove(temporary, path)
}
