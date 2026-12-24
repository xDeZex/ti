package orrery.app

import java.net.ServerSocket
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okio.ByteString.Companion.encodeUtf8
import okio.buffer
import okio.sink
import okio.source
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import orrery.app.platform.TcpNetwork
import orrery.app.platform.secureRandom
import orrery.game.GameId
import orrery.sync.Hello
import orrery.sync.HostKey
import orrery.sync.JoinCode
import orrery.sync.Lines
import orrery.sync.Link
import orrery.sync.PROTOCOL
import orrery.sync.Reign
import orrery.sync.Rest
import orrery.sync.Topic
import orrery.sync.Welcome
import orrery.sync.encode
import orrery.sync.openAsGuest
import orrery.sync.openAsHost

private val DEEP = "[".repeat(120_000)

/** A broken or hostile device that has the code. What it sends must cost it the connection, and the app nothing. */
@RunWith(RobolectricTestRunner::class)
class HostFaultTest {
    /** What would have ended the process: every exception that no coroutine or thread caught. */
    private fun uncaught(play: suspend Evening.(MutableList<Throwable>) -> Unit) {
        val escaped = CopyOnWriteArrayList<Throwable>()
        val before = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { _, e -> escaped += e }
        try {
            evening { play(escaped) }
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(before)
        }
    }

    private suspend fun raw(host: Player, code: String): Pair<Wire, Link> = withContext(Dispatchers.IO) {
        val wire = TcpNetwork().connect(host.address)
        wire.patience(10_000)
        wire to openAsGuest(wire.source, wire.sink, JoinCode.parse(code)!!)
    }

    private suspend fun assertNothingEscapes(escaped: List<Throwable>) {
        withTimeoutOrNull(5.seconds) { while (escaped.isEmpty()) delay(20) }
        assertEquals(emptyList(), escaped.map { it.javaClass.simpleName }, "escaped, which ends the app on a phone")
    }

    @Test
    fun `a deeply nested message does not end the host's app`() = uncaught { escaped ->
        val host = player()
        val (wire, link) = raw(host, host.share())
        link.send(DEEP.encodeUtf8())
        assertNothingEscapes(escaped)
        wire.close()
    }

    @Test
    fun `a deeply nested line brought to the host does not end its app`() = uncaught { escaped ->
        val host = player()
        val (wire, link) = raw(host, host.share())
        val lines = host.lines()
        link.send(Hello(PROTOCOL).encode())
        link.send(Rest(lines.size, listOf(DEEP), lines.size + 1).encode())
        assertNothingEscapes(escaped)
        wire.close()
    }

    @Test
    fun `a deeply nested battle does not end the host's app`() = uncaught { escaped ->
        val host = player()
        val (wire, link) = raw(host, host.share())
        // A battle of this app's version whose text is an act with its kind behind a deep value.
        val nested = "[".repeat(50_000)
        val battle = """{\"matchup\":$nested"""
        val word = """{"battle":{"stamp":{"reign":{"term":0,"host":""},"turn":1,"id":"x"},""" +
            """"version":$BATTLE_VERSION,"battle":"$battle"},"after":""}"""
        link.send(Hello(PROTOCOL).encode())
        link.send(Topic("battle", word).encode())
        assertNothingEscapes(escaped)
        wire.close()
    }

    @Test
    fun `a deeply nested line from a host does not end the joined app`() = uncaught { escaped ->
        val other = player()
        other.share()
        val lines = other.lines() + DEEP
        val guest = player()
        val code = JoinCode.parse("K7QM-2XRP")!!
        val game = GameId("000000001-abc")
        ServerSocket(0).use { server ->
            thread {
                runCatching {
                    val socket = server.accept()
                    socket.soTimeout = 10_000
                    val link =
                        openAsHost(socket.source().buffer(), socket.sink().buffer(), HostKey(code, secureRandom(16)))
                    link.receive()
                    link.send(Welcome(game, lines.size, Reign(1, "x")).encode())
                    link.send(Lines(0, lines).encode())
                    while (link.receive() != null) {}
                }
            }
            guest.app.sharing.join("127.0.0.1:${server.localPort}", code.toString())
            assertNothingEscapes(escaped)
        }
    }
}
