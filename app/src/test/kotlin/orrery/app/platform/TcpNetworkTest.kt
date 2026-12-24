package orrery.app.platform

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.ConnectException
import java.net.Socket
import java.net.SocketAddress
import java.net.SocketException
import java.net.SocketTimeoutException
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import org.junit.Test
import orrery.app.NoAddress
import orrery.app.NobodyListens

private const val THERE = "192.168.1.20:47800"

/** Which way an attempt went, and how long it was given. */
private data class Attempt(val bound: Boolean, val timeout: Int)

class TcpNetworkTest {
    private val attempts = mutableListOf<Attempt>()
    private var millis = 0L

    private inner class Fake(private val answer: (bound: Boolean, timeout: Int) -> Unit) : Socket() {
        var bound = false

        override fun connect(endpoint: SocketAddress, timeout: Int) {
            attempts += Attempt(bound, timeout)
            answer(bound, timeout)
        }

        override fun getInputStream(): InputStream = ByteArrayInputStream(ByteArray(0))

        override fun getOutputStream(): OutputStream = ByteArrayOutputStream()
    }

    private fun network(
        route: Route? = Route { (it as Fake).bound = true },
        answer: (bound: Boolean, timeout: Int) -> Unit = { _, _ -> },
    ) = TcpNetwork({ route }, { Fake(answer) }) { millis * 1_000_000 }

    private fun silence(timeout: Int): Nothing {
        millis += timeout
        throw SocketTimeoutException("connect timed out")
    }

    private fun refusal(): Nothing = throw ConnectException("Connection refused")

    @Test
    fun `the local network is taken first`() {
        network().connect(THERE).close()
        assertEquals(listOf(Attempt(bound = true, 2_500)), attempts)
    }

    @Test
    fun `what the local network does not reach is tried unbound, both within five seconds`() {
        network { bound, timeout -> if (bound) silence(timeout) }.connect(THERE).close()
        assertEquals(listOf(Attempt(bound = true, 2_500), Attempt(bound = false, 2_500)), attempts)
    }

    @Test
    fun `a system that refuses the binding leaves the whole time to the unbound attempt`() {
        network(Route { throw SocketException("EPERM") }).connect(THERE).close()
        assertEquals(listOf(Attempt(bound = false, 5_000)), attempts)
    }

    @Test
    fun `nobody listening is heard on either way`() {
        assertFailsWith<NobodyListens> {
            network { bound, timeout -> if (bound) refusal() else silence(timeout) }.connect(THERE)
        }
        assertFailsWith<NobodyListens> {
            network { bound, timeout -> if (bound) silence(timeout) else refusal() }.connect(THERE)
        }
        assertFailsWith<SocketTimeoutException> { network { _, timeout -> silence(timeout) }.connect(THERE) }
    }

    @Test
    fun `this device itself is not reached over the Wi-Fi`() {
        network().connect("127.0.0.1:47800").close()
        assertEquals(listOf(Attempt(bound = false, 5_000)), attempts)
    }

    @Test
    fun `what is no address is not tried`() {
        assertFailsWith<NoAddress> { network().connect("somewhere:0") }
        assertEquals(emptyList(), attempts)
    }
}
