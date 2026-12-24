package orrery.app.platform

import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowNetwork
import org.robolectric.shadows.ShadowNetworkCapabilities

@RunWith(RobolectricTestRunner::class)
class LocalNetworkTest {
    private val manager = RuntimeEnvironment.getApplication().getSystemService(ConnectivityManager::class.java)

    init {
        shadowOf(manager).clearAllNetworks()
    }

    private fun network(id: Int, vararg transports: Int, vpn: Boolean = false): Network {
        val capabilities = ShadowNetworkCapabilities.newInstance()
        transports.forEach { shadowOf(capabilities).addTransportType(it) }
        if (vpn) shadowOf(capabilities).removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
        val network = ShadowNetwork.newInstance(id)
        shadowOf(manager).addNetwork(network, null)
        shadowOf(manager).setNetworkCapabilities(network, capabilities)
        return network
    }

    @Test
    fun `mobile data alone is no local network`() {
        network(1, NetworkCapabilities.TRANSPORT_CELLULAR)
        assertNull(localNetwork(manager))
    }

    @Test
    fun `the Wi-Fi comes before the cable, and neither a VPN over it nor mobile data is taken`() {
        network(1, NetworkCapabilities.TRANSPORT_CELLULAR)
        network(2, NetworkCapabilities.TRANSPORT_VPN, NetworkCapabilities.TRANSPORT_WIFI, vpn = true)
        val cable = network(3, NetworkCapabilities.TRANSPORT_ETHERNET)
        assertEquals(cable, localNetwork(manager))
        val wifi = network(4, NetworkCapabilities.TRANSPORT_WIFI)
        assertEquals(wifi, localNetwork(manager))
    }
}
