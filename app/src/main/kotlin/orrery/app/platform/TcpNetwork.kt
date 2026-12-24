package orrery.app.platform

import java.net.ConnectException
import java.net.Inet4Address
import java.net.InetAddress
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
import orrery.app.NoAddress
import orrery.app.NobodyListens
import orrery.app.Wire
import orrery.app.logger

private const val DEFAULT_PORT = 47800

/** For one address, all its attempts together: the caller's limit for it has the handshake in it too. */
private const val CONNECT_TIMEOUT = 5_000

/** Of that, what the attempt over the local network may take, so that one by the system's routes is left. */
private const val LOCAL_TIMEOUT = 2_500
private const val NANOS_PER_MILLI = 1_000_000

/** What Android calls Wi-Fi, a cable, and the networks a phone makes itself; a VPN or the mobile network come after. */
private val LOCAL_NETWORKS = listOf("wlan", "swlan", "ap", "eth", "en", "rndis")

/** Mobile data (rmnet, ccmni, pdp), its IPv4 over IPv6 (v4-, clat), and tunnels. */
private val NOT_IN_THE_ROOM =
    listOf("rmnet", "r_rmnet", "rev_rmnet", "ccmni", "pdp", "v4-", "clat", "tun", "ppp", "ipsec")

/** Sends what a socket does over one network of this device. Given to a socket before it connects. */
fun interface Route {
    /** @throws okio.IOException when the system does not let it, as under a VPN that nothing may go around */
    fun bind(socket: Socket)
}

/**
 * The local network. What goes over it is sealed by its users.
 *
 * @param local the way to the network the other devices are on, if the system knows one; see [localRoute]
 */
class TcpNetwork(
    private val local: () -> Route? = { null },
    private val newSocket: () -> Socket = ::Socket,
    private val nanos: () -> Long = System::nanoTime,
) : Network {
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

    /** By the [local] network first, then as the system routes it: the device with the hotspot is on no network. */
    override fun connect(address: String): Wire {
        val there = address.toSocketAddress()
        val since = nanos()
        var refused: IOException? = null
        val route = if (there.address.isLoopbackAddress) null else local()
        if (route != null) {
            try {
                return open(there, LOCAL_TIMEOUT, route)
            } catch (e: IOException) {
                logger.log(Level.FINE, "Not reached over the local network", e)
                refused = e.takeIf { it.isRefusal() }
            }
        }
        val spent = ((nanos() - since) / NANOS_PER_MILLI).toInt()
        try {
            // Never 0, which would be no limit at all.
            return open(there, (CONNECT_TIMEOUT - spent).coerceAtLeast(1), route = null)
        } catch (e: IOException) {
            // One way may reach the device and the other nothing, so a refusal on either counts.
            val refusal = e.takeIf { it.isRefusal() } ?: refused
            throw if (refusal != null) NobodyListens(refusal) else e
        }
    }

    private fun open(there: InetSocketAddress, timeout: Int, route: Route?): Wire {
        val socket = newSocket()
        try {
            route?.bind(socket)
            socket.connect(there, timeout)
            return TcpWire(socket)
        } catch (e: IOException) {
            socket.close()
            throw e
        }
    }
}

// Neither the runtime nor Android has a type of its own for it, but both have the word.
private fun IOException.isRefusal() = this is ConnectException && "refused" in message.orEmpty()

private fun String.toSocketAddress(): InetSocketAddress {
    val host = trim().substringBeforeLast(':')
    val port = if (':' in this) trim().substringAfterLast(':').toIntOrNull() else DEFAULT_PORT
    if (host.isBlank() || port == null || port !in 1..65_535) throw NoAddress("not an address")
    return InetSocketAddress(host, port).also { if (it.isUnresolved) throw NoAddress("no such address") }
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

private fun siteLocalAddresses(): List<String> = ownAddresses(
    NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
        .filter { it.isUp && !it.isLoopback }
        .map { it.name to it.inetAddresses.toList() },
)

/**
 * Of the [interfaces] that are up, by name, the addresses another device in the room may reach, the likeliest first. A
 * carrier or a VPN gives out private addresses too, which nobody there can use. A name that is not known stays in.
 */
internal fun ownAddresses(interfaces: List<Pair<String, List<InetAddress>>>): List<String> = interfaces
    .filterNot { (name, _) -> NOT_IN_THE_ROOM.any(name::startsWith) }
    .sortedBy { (name, _) ->
        LOCAL_NETWORKS.indexOfFirst(name::startsWith).let { if (it < 0) LOCAL_NETWORKS.size else it }
    }
    .flatMap { it.second }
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
