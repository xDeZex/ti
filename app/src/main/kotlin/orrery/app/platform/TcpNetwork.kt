package orrery.app.platform

import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom
import java.util.logging.Level
import okio.BufferedSink
import okio.BufferedSource
import okio.ByteString
import okio.ByteString.Companion.toByteString
import okio.IOException
import okio.buffer
import okio.sink
import okio.source
import orrery.app.Door
import orrery.app.Network
import orrery.app.Wire
import orrery.app.logger

private const val DEFAULT_PORT = 47800
private const val CONNECT_TIMEOUT = 5_000

/** What Android calls Wi-Fi, a cable, and the networks a phone makes itself; a VPN or the mobile network come after. */
private val LOCAL_NETWORKS = listOf("wlan", "swlan", "ap", "eth", "en", "rndis")

/** The local network. What goes over it is sealed by its users. */
class TcpNetwork : Network {
    override fun listen(port: Int): Door {
        for (wanted in setOf(port, DEFAULT_PORT) - 0) {
            try {
                return TcpDoor(listenOn(wanted))
            } catch (e: IOException) { // Another app has the port.
                logger.log(Level.FINE, "Port $wanted is taken", e)
            }
        }
        return TcpDoor(listenOn(0))
    }

    private fun listenOn(port: Int): ServerSocket {
        val socket = ServerSocket()
        try {
            // Or the port would stay taken for a minute after the last sharing.
            socket.reuseAddress = true
            socket.bind(InetSocketAddress(port))
        } catch (e: IOException) {
            socket.close()
            throw e
        }
        return socket
    }

    override fun connect(address: String): Wire {
        val socket = Socket()
        try {
            socket.connect(address.toSocketAddress(), CONNECT_TIMEOUT)
            return TcpWire(socket)
        } catch (e: IOException) {
            socket.close()
            throw e
        }
    }
}

private fun String.toSocketAddress(): InetSocketAddress {
    val host = trim().substringBeforeLast(':')
    val port = if (':' in this) trim().substringAfterLast(':').toIntOrNull() else DEFAULT_PORT
    if (host.isBlank() || port == null || port !in 1..65_535) throw IOException("not an address")
    return InetSocketAddress(host, port).also { if (it.isUnresolved) throw IOException("no such address") }
}

private class TcpDoor(private val socket: ServerSocket) : Door {
    override val port = socket.localPort
    override val addresses get() = siteLocalAddresses().map { "$it:$port" }

    override val closed get() = socket.isClosed

    override fun accept(): Wire {
        val guest = socket.accept()
        try {
            return TcpWire(guest)
        } catch (e: IOException) {
            guest.close()
            throw e
        }
    }

    override fun close() = socket.close()
}

private fun siteLocalAddresses(): List<String> = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
    .filter { it.isUp && !it.isLoopback }
    .sortedBy { network ->
        LOCAL_NETWORKS.indexOfFirst(network.name::startsWith).let { if (it < 0) LOCAL_NETWORKS.size else it }
    }
    .flatMap { it.inetAddresses.toList() }
    .filter { it is Inet4Address && it.isSiteLocalAddress }
    .mapNotNull { it.hostAddress }

private class TcpWire(private val socket: Socket) : Wire {
    init {
        // Each message is a tap or its answer: none waits for more to go with it.
        socket.tcpNoDelay = true
    }

    override val from = socket.inetAddress?.hostAddress.orEmpty()
    override val source: BufferedSource = socket.source().buffer()
    override val sink: BufferedSink = socket.sink().buffer()

    override fun patience(milliseconds: Int) {
        socket.soTimeout = milliseconds
    }

    override fun finish() = socket.shutdownOutput()

    override fun close() = socket.close()
}

fun secureRandom(bytes: Int): ByteString = ByteArray(bytes).also(SecureRandom()::nextBytes).toByteString()
