package orrery.app.platform

import java.net.InetAddress
import kotlin.test.assertEquals
import org.junit.Test

class OwnAddressesTest {
    private fun on(name: String, vararg addresses: String) = name to addresses.map(InetAddress::getByName)

    @Test
    fun `mobile data and tunnels give no address`() {
        val away = listOf("rmnet_data0", "r_rmnet_data0", "ccmni0", "pdp0", "v4-rmnet_data0", "clat4", "tun0", "ppp0")
        assertEquals(emptyList(), ownAddresses(away.map { on(it, "10.11.12.13") }))
    }

    @Test
    fun `wifi comes first, then a hotspot, a cable, usb and names that are not known`() {
        val interfaces = listOf(
            on("bt-pan", "192.168.44.1"),
            on("rndis0", "192.168.42.129"),
            on("eth0", "192.168.3.2"),
            on("ap0", "192.168.2.1"),
            on("rmnet0", "10.0.0.1"),
            on("wlan0", "192.168.1.20"),
        )
        assertEquals(
            listOf("192.168.1.20", "192.168.2.1", "192.168.3.2", "192.168.42.129", "192.168.44.1"),
            ownAddresses(interfaces),
        )
    }

    @Test
    fun `only private IPv4 addresses are given`() {
        assertEquals(listOf("172.16.0.5"), ownAddresses(listOf(on("wlan0", "fe80::1", "8.8.8.8", "172.16.0.5"))))
    }
}
