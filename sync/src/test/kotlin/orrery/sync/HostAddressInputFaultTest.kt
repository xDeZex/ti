package orrery.sync

import kotlin.test.Test
import kotlin.test.assertEquals
import orrery.game.GameId
import orrery.testkit.game

/** What a host says about where it is gets stored and connected to, so it is held to what a link is held to. */
class HostAddressInputFaultTest {
    @Test
    fun `a host cannot send a device to a name or an address outside the local network`() {
        val play = game(seats = 3)
        val guest = Guest({ emptyList() }) { play.state }
        guest.hello(copy = null, reign = null)
        guest.receive(Welcome(GameId("one"), 2, Reign(1, "host")), now = 0)
        guest.receive(Lines(0, listOf("header", "a")), now = 0)
        val told = guest.receive(Topic("addresses", "evil.example.com:80\n8.8.8.8:53\n192.168.1.20:47800"), now = 0)
        assertEquals(listOf(GuestStep.Reachable(listOf("192.168.1.20:47800"))), told)
    }
}
