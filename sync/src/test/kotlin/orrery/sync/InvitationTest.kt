package orrery.sync

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class InvitationTest {
    private val code = JoinCode.parse("K7QM-2XRP")!!
    private val link = "orrery://join/1/K7QM2XRP/192.168.1.20:47800,10.0.0.2:47800"

    private fun broken(vararg links: String) =
        links.forEach { assertEquals(InvitationLink.Broken, InvitationLink.read(it), it) }

    @Test
    fun `an invitation is written as a link and read back`() {
        val invitation = Invitation(listOf("192.168.1.20:47800", "10.0.0.2:47800"), code)
        assertEquals(link, invitation.link)
        assertEquals(invitation, InvitationLink.read(link))
    }

    @Test
    fun `private and link-local addresses are taken`() {
        for (address in listOf("10.0.2.2", "172.16.0.1", "172.31.255.255", "192.168.0.1", "169.254.7.7")) {
            val read = InvitationLink.read("orrery://join/1/K7QM2XRP/$address:47800")
            assertEquals(Invitation(listOf("$address:47800"), code), read)
        }
    }

    @Test
    fun `no name, public address or odd number gets through`() {
        val addresses = listOf(
            "example.com:47800", "localhost:47800", "8.8.8.8:47800", "127.0.0.1:47800", "0.0.0.0:47800",
            "172.15.0.1:47800", "172.32.0.1:47800", "192.169.1.1:47800", "192.168.1.256:47800", "192.168.1:47800",
            "192.168.1.020:47800", "3232235796:47800", "[fe80::1]:47800", "192.168.1.20", "192.168.1.20:",
            "192.168.1.20:80", "192.168.1.20:65536", "192.168.1.20:+4780", " 192.168.1.20:47800",
            "192.168.1.20:47800 ", "user@192.168.1.20:47800", "192.168.1.20.example.com:47800",
        )
        broken(*addresses.map { "orrery://join/1/K7QM2XRP/$it" }.toTypedArray())
    }

    @Test
    fun `what is not written as an invitation is broken`() {
        val at = "192.168.1.20:47800"
        broken(
            "orrery://join/",
            "orrery://join/1",
            "orrery://join/1/K7QM2XRP",
            "orrery://join/1/K7QM2XRP/",
            "orrery://join/0/K7QM2XRP/$at",
            "orrery://join/x/K7QM2XRP/$at",
            "orrery://join/1/K7QM-2XRP/$at",
            "orrery://join/1/k7qm2xrp/$at",
            "orrery://join/1/K7QM2XR/$at",
            "orrery://join/1/K7QM2XRP/$at/more",
            "orrery://join/1/K7QM2XRP/$at?x=1",
            "orrery://join/1/K7QM2XRP/$at,",
            "orrery://join/1/K7QM2XRP/$at,8.8.8.8:47800",
            "orrery://join/1/K7QM2XRP/" + List(5) { at }.joinToString(","),
            "orrery://join/2/" + "x".repeat(200),
        )
    }

    @Test
    fun `a later format is told apart`() {
        assertEquals(InvitationLink.Newer, InvitationLink.read("orrery://join/2/whatever?it=says"))
        assertEquals(InvitationLink.Newer, InvitationLink.read("orrery://join/17"))
    }

    @Test
    fun `other links are no invitations`() {
        for (other in listOf("", "https://example.com/", "orrery://other/1", "ORRERY://join/1")) {
            assertNull(InvitationLink.read(other), other)
        }
    }

    @Test
    fun `a host's invitation holds the first addresses a link may carry`() {
        val own = listOf("100.64.0.1:47800") + (1..6).map { "192.168.1.$it:47800" }
        assertEquals((1..4).map { "192.168.1.$it:47800" }, Invitation.of(own, code)?.addresses)
        assertNull(Invitation.of(listOf("100.64.0.1:47800"), code))
    }
}
