package orrery.app

import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.time.TimeSource
import kotlinx.coroutines.flow.first
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import orrery.game.event.NoteSet
import orrery.testkit.ANNA

/** A hostile device on the same network. */
@RunWith(RobolectricTestRunner::class)
class HostFaultFloodTest {
    @Test
    fun `a flood of idle connections from a few addresses does not lock out a guest`() = evening {
        val host = player()
        val code = host.share()
        val port = host.network.port
        val running = AtomicBoolean(true)
        val made = AtomicInteger()
        // Eight source addresses, no code, not a byte sent: only new connections, one every few milliseconds.
        val flood = thread {
            val open = ArrayDeque<Socket>()
            var next = 0
            while (running.get()) {
                runCatching {
                    val socket = Socket()
                    socket.bind(InetSocketAddress("127.0.0.${2 + next++ % 8}", 0))
                    socket.connect(InetSocketAddress("127.0.0.1", port), 1_000)
                    open += socket
                    made.incrementAndGet()
                }
                while (open.size > 32) open.removeFirst().close()
                Thread.sleep(5)
            }
            open.forEach(Socket::close)
        }
        try {
            val guest = player()
            var connected = 0
            val started = TimeSource.Monotonic.markNow()
            repeat(5) {
                guest.app.sharing.join(host.address, code)
                val after = guest.app.sharing.state.first {
                    (it is SharingState.Following && it.connected) || (it is SharingState.Alone && it.problem != null)
                }
                if (after is SharingState.Following) {
                    connected++
                    guest.app.sharing.leave()
                }
            }
            println("$connected of 5 joins, ${made.get()} flood connections in ${started.elapsedNow()}")
            assertTrue(connected == 5, "only $connected of 5 joins got in during the flood (${made.get()} connections)")
        } finally {
            running.set(false)
            flood.join()
        }
    }

    /** A device with the code brings a long tail of records; all of it is worked through on the main thread. */
    @Test
    fun `lines brought by a joined device do not hold the main thread for seconds`() = evening {
        val host = player()
        host.share()
        host.app.session.perform { listOf(NoteSet(ANNA, "x")) }
        val line = host.lines().last()
        val brought = List(40_000) { line }
        val started = TimeSource.Monotonic.markNow()
        host.app.session.take(brought)
        val took = started.elapsedNow()
        println("40000 lines taken in $took")
        assertTrue(took.inWholeSeconds < 5, "the main thread was held for $took by ${brought.size} lines")
    }
}
