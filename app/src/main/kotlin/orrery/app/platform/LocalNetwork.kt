package orrery.app.platform

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import java.util.logging.Level
import orrery.app.logger

private val LOCAL_TRANSPORTS = listOf(NetworkCapabilities.TRANSPORT_WIFI, NetworkCapabilities.TRANSPORT_ETHERNET)

/**
 * The way over [localNetwork], asked for anew each time. A socket that is not bound takes the routes of the default
 * network, which is mobile data beside a Wi-Fi without internet: nothing sent there reaches the room.
 */
fun localRoute(context: Context): () -> Route? {
    val manager = context.getSystemService(ConnectivityManager::class.java)
    return {
        manager?.let(::localNetwork)?.let { network -> Route { network.bindSocket(it) } }
    }
}

/**
 * The Wi-Fi this device is on, or else the cable; no VPN, which passes for what it runs over. Null where there is
 * neither, as on a device that only makes a hotspot, or when the system does not say.
 */
internal fun localNetwork(manager: ConnectivityManager): Network? = try {
    @Suppress("DEPRECATION") // What replaces it follows the changes; this asks once, at a connection.
    val networks = manager.allNetworks
    val own = networks.mapNotNull { network ->
        manager.getNetworkCapabilities(network)
            ?.takeIf { it.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN) }
            ?.let { network to it }
    }
    LOCAL_TRANSPORTS.firstNotNullOfOrNull { transport -> own.firstOrNull { it.second.hasTransport(transport) }?.first }
} catch (e: RuntimeException) {
    logger.log(Level.WARNING, "The networks cannot be listed", e)
    null
}
