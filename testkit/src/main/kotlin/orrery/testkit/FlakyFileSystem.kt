package orrery.testkit

import okio.FileHandle
import okio.FileSystem
import okio.ForwardingFileSystem
import okio.IOException
import okio.Path

/** [delegate] with the faults of a real disk, switched on by a test. They reach files opened as a [FileHandle]. */
class FlakyFileSystem(delegate: FileSystem) : ForwardingFileSystem(delegate) {
    /** The next write puts down half of its bytes and fails, as on a full disk. */
    var failNextWrite = false

    /** So many flushes to come fail. */
    var failingFlushes = 0

    /** Every attempt to cut a file fails. */
    var failResizes = false

    /** Every close fails, after closing. */
    var failCloses = false

    override fun openReadWrite(file: Path, mustCreate: Boolean, mustExist: Boolean): FileHandle =
        Flaky(super.openReadWrite(file, mustCreate, mustExist))

    private inner class Flaky(private val file: FileHandle) : FileHandle(readWrite = true) {
        override fun protectedRead(fileOffset: Long, array: ByteArray, arrayOffset: Int, byteCount: Int) =
            file.read(fileOffset, array, arrayOffset, byteCount)

        override fun protectedWrite(fileOffset: Long, array: ByteArray, arrayOffset: Int, byteCount: Int) {
            if (failNextWrite) {
                failNextWrite = false
                file.write(fileOffset, array, arrayOffset, byteCount / 2)
                throw IOException("the disk is full")
            }
            file.write(fileOffset, array, arrayOffset, byteCount)
        }

        override fun protectedFlush() {
            if (failingFlushes > 0) {
                failingFlushes--
                throw IOException("flush failed")
            }
            file.flush()
        }

        override fun protectedResize(size: Long) {
            if (failResizes) throw IOException("resize failed")
            file.resize(size)
        }

        override fun protectedSize() = file.size()

        override fun protectedClose() {
            file.close()
            if (failCloses) throw IOException("close failed")
        }
    }
}
