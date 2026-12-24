package orrery.app

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import okio.Pipe
import okio.buffer
import orrery.app.platform.TcpNetwork
import orrery.app.platform.secureRandom
import orrery.sync.HostKey
import orrery.sync.JoinCode
import orrery.sync.Link
import orrery.sync.Topic
import orrery.sync.openAsGuest
import orrery.sync.openAsHost

private const val SMALL = 64L * 1024

/** What is sent to a device that reads nothing: a small pipe is full at once, and all else waits. */
class TalkTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val means = SharingMeans(scope, Dispatchers.IO, TcpNetwork(), ::secureRandom)
    private val up = Pipe(SMALL)
    private val down = Pipe(SMALL)
    private val closed = CountDownLatch(1)
    private val message = Topic("battle", "x".repeat(100_000))

    private val wire = object : Wire {
        override val from = "here"
        override val source = up.source.buffer()
        override val sink = down.sink.buffer()

        override fun patience(milliseconds: Int) = Unit

        override fun finish() = Unit

        override fun close() = closed.countDown()
    }

    private fun link(): Link {
        val code = JoinCode.of(secureRandom(5))
        val key = HostKey(code, secureRandom(16))
        var link: Link? = null
        val host = thread { link = openAsHost(wire.source, wire.sink, key) }
        openAsGuest(down.source.buffer(), up.sink.buffer(), code)
        host.join()
        return assertNotNull(link)
    }

    @AfterTest
    fun end() {
        // Ends what still blocks on it.
        down.cancel()
        scope.cancel()
    }

    @Test
    fun `a device that reads nothing is cut off before much waits for it`() {
        val talk = Talk(wire, link(), means)
        repeat(20) { talk.send(message) }
        assertEquals(1, closed.count, "a slow one gets its time")
        repeat(30) { talk.send(message) }
        assertTrue(closed.await(20, TimeUnit.SECONDS))
    }

    @Test
    fun `a long game goes out whole to one that joins`() {
        val talk = Talk(wire, link(), means, catchUp = 10_000_000)
        repeat(100) { talk.send(message) }
        assertEquals(1, closed.count)
    }
}
