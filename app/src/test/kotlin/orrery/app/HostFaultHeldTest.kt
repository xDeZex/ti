package orrery.app

import java.net.Socket
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okio.IOException
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import orrery.app.platform.TcpNetwork
import orrery.sync.JoinCode
import orrery.sync.openAsGuest

/** Probes against devices without the code that the host withstands. */
@RunWith(RobolectricTestRunner::class)
class HostFaultHeldTest {
    /** True once the host has closed; false when it is still open after the socket's time limit. */
    private fun Socket.isShut(): Boolean = try {
        while (getInputStream().read() >= 0) {}
        true
    } catch (_: java.net.SocketTimeoutException) {
        false
    } catch (_: java.io.IOException) {
        true
    }

    private fun Player.socket() = Socket("127.0.0.1", network.port).apply { soTimeout = 5_000 }

    @Test
    fun `idle connections from one address do not lock out a guest`() = evening {
        val host = player()
        val code = host.share()
        val idle = withContext(Dispatchers.IO) { List(100) { host.socket() } }
        val guest = player()
        guest.join(host, code)
        idle.forEach(Socket::close)
    }

    @Test
    fun `one byte now and then does not outlast the handshake limit`() = evening {
        val host = player(handshake = 500.milliseconds)
        host.share()
        val socket = host.socket()
        val shut = withContext(Dispatchers.IO) {
            val bytes = "ORRY".toByteArray() + byteArrayOf(1) + ByteArray(20) { 4 }
            var sent = 0
            try {
                for (byte in bytes) {
                    socket.getOutputStream().write(byte.toInt())
                    sent++
                    Thread.sleep(100)
                }
            } catch (_: java.io.IOException) {
            }
            socket.isShut()
        }
        assertEquals(true, shut)
    }

    @Test
    fun `a huge frame before the code is checked closes the connection`() = evening {
        val host = player()
        host.share()
        val socket = host.socket()
        val shut = withContext(Dispatchers.IO) {
            val guest = java.io.DataOutputStream(socket.getOutputStream())
            guest.write("ORRY".toByteArray() + byteArrayOf(1))
            // The generator of P-256, a point that is on the curve.
            val point = "046b17d1f2e12c4247f8bce6e563a440f277037d812deb33a0f4a13945d898c296" +
                "4fe342e2fe1a7f9b8ee7eb4a7c0f9e162bce33576b315ececbb6406837bf51f5"
            guest.write(point.chunked(2).map { it.toInt(16).toByte() }.toByteArray())
            guest.writeInt(Int.MAX_VALUE)
            guest.flush()
            socket.isShut()
        }
        assertEquals(true, shut)
    }

    /** Counts only: nothing slows or stops a guesser, and 40 bits are what stands against it. */
    @Test
    fun `wrong codes are not counted against anybody`() = evening {
        val host = player()
        val code = host.share()
        val refused = withContext(Dispatchers.IO) {
            var refused = 0
            val started = System.nanoTime()
            repeat(25) { attempt ->
                val wire = TcpNetwork().connect(host.address)
                wire.patience(10_000)
                try {
                    openAsGuest(wire.source, wire.sink, JoinCode.parse("0000-%04d".format(attempt))!!)
                } catch (_: IOException) {
                    refused++
                }
                wire.close()
            }
            println("25 wrong codes, $refused refused, ${(System.nanoTime() - started) / 1_000_000} ms")
            refused
        }
        assertEquals(25, refused)
        delay(100)
        player().join(host, code)
    }
}
