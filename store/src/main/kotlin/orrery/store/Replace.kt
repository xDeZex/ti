package orrery.store

import okio.ByteString
import okio.ByteString.Companion.encodeUtf8
import okio.FileSystem
import okio.IOException
import okio.Path

/** [replace] for text. */
internal fun FileSystem.replace(path: Path, text: String) = replace(path, text.encodeUtf8())

/**
 * Puts [content] in the place of what [path] held, in one step and on the disk itself. It is written to [temporary]
 * beside it first, which does not stay behind when that fails.
 *
 * @throws okio.IOException when it cannot be saved; the file is then as it was
 */
internal fun FileSystem.replace(path: Path, content: ByteString, temporary: String = "${path.name}.tmp") {
    val directory = checkNotNull(path.parent) { "$path has no directory" }
    val written = directory / temporary
    createDirectories(directory)
    delete(written)
    try {
        openReadWrite(written).use { it.add(content) }
        atomicMove(written, path)
    } catch (failure: IOException) {
        // On a full disk the half-written file would keep what room there is.
        try {
            delete(written)
        } catch (e: IOException) {
            failure.addSuppressed(e)
        }
        throw failure
    }
}
