package orrery.sync

import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertFailsWith
import okio.Buffer
import okio.ByteString.Companion.encodeUtf8
import okio.ForwardingSink
import okio.IOException
import okio.Pipe
import okio.buffer

/** Holds: what a listener recorded of a guest opens nothing a second time. */
class HostFaultReplayTest {
    @Test
    fun `a recorded handshake replayed to the host is refused`() {
        val code = JoinCode.parse("K7QM-2XRP")!!
        val key = HostKey(code, "0123456789abcdef".encodeUtf8())
        val up = Pipe(1L shl 20).apply { source.timeout().timeout(20, TimeUnit.SECONDS) }
        val down = Pipe(1L shl 20).apply { source.timeout().timeout(20, TimeUnit.SECONDS) }
        val recorded = Buffer()
        val recording = object : ForwardingSink(up.sink) {
            override fun write(source: Buffer, byteCount: Long) {
                source.copyTo(recorded, 0, byteCount)
                super.write(source, byteCount)
            }
        }
        val hosting = thread { openAsHost(up.source.buffer(), down.sink.buffer(), key) }
        openAsGuest(down.source.buffer(), recording.buffer(), code)
        hosting.join()
        assertFailsWith<IOException> { openAsHost(recorded, Buffer(), key) }
    }
}
