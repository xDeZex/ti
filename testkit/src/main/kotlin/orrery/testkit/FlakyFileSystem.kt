package orrery.testkit

import okio.FileHandle
import okio.FileSystem
import okio.ForwardingFileSystem
import okio.IOException
import okio.Path

/** [delegate] with the faults of a real disk, switched on by a test. Those of reading and writing reach files opened as a [FileHandle]. */
class FlakyFileSystem(delegate: FileSystem) : ForwardingFileSystem(delegate) {
    /** The next write puts down half of its bytes and fails, as on a full disk. */
    var failNextWrite = false

    /** So many flushes to come fail. */
    var failingFlushes = 0

    /** Every attempt to cut a file fails. */
    var failResizes = false

    /** Every close fails, after closing. */
    var failCloses = false

    /**
     * The process dies at the change of the disk that brings this to nothing, as [onDeath] is told: half of a write is
     * put down, of any other change nothing. None while it is negative.
     */
    var fuse = -1
    var onDeath: () -> Unit = {}

    /** Nothing is opened to be written, and nothing changed: what a dead process still tries. */
    var dead = false

    private fun beforeChange(half: () -> Unit = {}) {
        if (dead) throw IOException("dead")
        if (fuse < 0 || fuse-- > 0) return
        half()
        onDeath()
        throw IOException("died")
    }

    override fun openReadWrite(file: Path, mustCreate: Boolean, mustExist: Boolean): FileHandle {
        if (dead) throw IOException("dead")
        return Flaky(super.openReadWrite(file, mustCreate, mustExist))
    }

    override fun atomicMove(source: Path, target: Path) {
        beforeChange()
        super.atomicMove(source, target)
    }

    override fun delete(path: Path, mustExist: Boolean) {
        beforeChange()
        super.delete(path, mustExist)
    }

    private inner class Flaky(private val file: FileHandle) : FileHandle(readWrite = true) {
        override fun protectedRead(fileOffset: Long, array: ByteArray, arrayOffset: Int, byteCount: Int) =
            file.read(fileOffset, array, arrayOffset, byteCount)

        override fun protectedWrite(fileOffset: Long, array: ByteArray, arrayOffset: Int, byteCount: Int) {
            beforeChange { file.write(fileOffset, array, arrayOffset, byteCount / 2) }
            if (failNextWrite) {
                failNextWrite = false
                file.write(fileOffset, array, arrayOffset, byteCount / 2)
                throw IOException("the disk is full")
            }
            file.write(fileOffset, array, arrayOffset, byteCount)
        }

        override fun protectedFlush() {
            beforeChange()
            if (failingFlushes > 0) {
                failingFlushes--
                throw IOException("flush failed")
            }
            file.flush()
        }

        override fun protectedResize(size: Long) {
            beforeChange()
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
