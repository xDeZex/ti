package orrery.app

import java.net.ServerSocket
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import orrery.app.platform.secureRandom
import orrery.game.SeatId
import orrery.game.event.NoteSet
import orrery.game.round.activeSeat
import orrery.game.round.endTurn
import orrery.sync.Hello
import orrery.sync.JoinCode
import orrery.sync.LINK_VERSION
import orrery.sync.Link
import orrery.sync.PROTOCOL
import orrery.sync.encode
import orrery.sync.openAsGuest
import orrery.testkit.ANNA
import orrery.testkit.BEN

/** The handshake, codes and strangers, on whole apps over real sockets, as in [SyncTest]. */
@RunWith(RobolectricTestRunner::class)
class SyncHandshakeTest {
    @Test
    fun `another code gets nothing`() = evening {
        val host = player()
        val guest = player()
        val code = host.share()
        guest.app.sharing.join(host.address, if (code == "0000-0000") "0000-0001" else "0000-0000")
        assertEquals(SharingState.Joining, guest.sharing)
        assertTrue("code" in assertNotNull(guest.untilSharing<SharingState.Alone>().problem))
        assertNull(guest.app.session.state.value)
        assertEquals(emptyList(), guest.app.savedGames())
        assertEquals(0, assertIs<SharingState.Hosting>(host.sharing).guests)

        guest.join(host, code)
        assertSame(host, guest)
    }

    @Test
    fun `a newer app that joins an older one is told so, and so is the host`() = versionsApart(
        joining = LINK_VERSION + 1,
        guestIsTold = "older Orrery. Update Orrery on that device",
        hostIsTold = "newer. Update Orrery on this device",
    )

    @Test
    fun `an older app that joins a newer one is told so, and so is the host`() = versionsApart(
        joining = LINK_VERSION - 1,
        guestIsTold = "newer Orrery. Update Orrery on this device",
        hostIsTold = "older. Update Orrery on that device",
    )

    /** A device that speaks version [joining] of the handshake tries to join, with the right code. */
    private fun versionsApart(joining: Int, guestIsTold: String, hostIsTold: String) = evening {
        val host = player()
        val guest = player(version = joining)
        val code = host.share()
        guest.app.sharing.join(host.address, code)
        val told = assertNotNull(host.untilSharing<SharingState.Hosting> { it.notice != null }.notice)
        assertTrue(hostIsTold in told, told)
        val problem = assertNotNull(guest.untilSharing<SharingState.Alone> { it.problem != null }.problem)
        assertTrue(guestIsTold in problem, problem)
        assertNull(host.shown.problem, "nothing unproven goes into the game")
        assertEquals(emptyList(), guest.app.savedGames())
        host.untilSharing<SharingState.Hosting> { it.notice == null }
    }

    @Test
    fun `what is no code or no address says so`() = evening {
        val guest = player()
        guest.app.sharing.join("127.0.0.1:1", "K7QM")
        assertNotNull(assertIs<SharingState.Alone>(guest.sharing).problem)
        for (address in listOf("127.0.0.1:1", "nowhere:x", "", ":5", "127.0.0.1:99999")) {
            guest.app.sharing.join(address, "K7QM-2XRP")
            val problem = assertNotNull(guest.untilSharing<SharingState.Alone>().problem, address)
            assertTrue((if (address == "127.0.0.1:1") "shares no game now" else "not an address") in problem, problem)
        }
        guest.app.sharing.host()
        assertNotNull(assertIs<SharingState.Alone>(guest.sharing).problem)
    }

    @Test
    fun `a device that is there but says nothing sensible is not blamed on the code`() = evening {
        val guest = player(handshake = 300.milliseconds)
        ServerSocket(0).use { mute ->
            guest.app.sharing.join("127.0.0.1:${mute.localPort}", "K7QM-2XRP")
            val problem = assertNotNull(guest.untilSharing<SharingState.Alone>().problem)
            assertTrue("broke off" in problem, problem)
        }
    }

    @Test
    fun `an address where nobody is says what to do about the network`() = evening {
        val guest = player()
        guest.away()
        guest.app.sharing.join("192.168.1.20:47800", "K7QM-2XRP")
        val problem = assertNotNull(guest.untilSharing<SharingState.Alone>().problem)
        assertTrue("same Wi-Fi" in problem && "hotspot" in problem, problem)
    }

    /** A connection that says nothing. */
    private suspend fun Player.idler(): Wire = withContext(Dispatchers.IO) { network.connect(address) }

    @Test
    fun `strangers who say nothing keep nobody out`() = evening {
        val host = player()
        val guest = player()
        val code = host.share()
        val idlers = List(12) { host.idler() }
        guest.join(host, code)
        assertSame(host, guest)
        idlers.forEach(Wire::close)
    }

    @Test
    fun `a connection that fails while it is let in stops nothing`() = evening {
        val host = player()
        val guest = player()
        host.network.failures.set(2)
        val code = host.share()
        val failed = List(2) { host.idler() }
        guest.join(host, code)
        assertSame(host, guest)
        failed.forEach(Wire::close)
    }

    @Test
    fun `sharing stops in words when nobody can connect any more`() = evening {
        val host = player()
        host.share()
        assertNotNull(host.network.door).close()
        val alone = host.untilSharing<SharingState.Alone>()
        assertTrue("cannot reach" in assertNotNull(alone.problem))
    }

    /** A device that has the code and does as the test says. */
    private suspend fun Player.stranger(code: String): Link = withContext(Dispatchers.IO) {
        val wire = network.connect(address)
        openAsGuest(wire.source, wire.sink, assertNotNull(JoinCode.parse(code)))
    }

    @Test
    fun `a device that falls silent is counted as gone`() = evening {
        val host = player(silence = 500.milliseconds)
        val silent = host.stranger(host.share())
        silent.send(Hello(PROTOCOL).encode())
        host.untilSharing<SharingState.Hosting> { it.guests == 1 }
        host.untilSharing<SharingState.Hosting> { it.guests == 0 }
        host.play { endTurn(ANNA) }
        assertEquals(BEN, host.shown.game.activeSeat())
    }

    @Test
    fun `a tap that gets no answer says that it waits, until it has one or the connection is gone`() = evening {
        val host = player()
        val guest = player(silence = 3.seconds)
        guest.join(host, host.share())
        guest.play { endTurn(ANNA) }
        guest.until { it.activeSeat() == BEN }
        assertEquals(SharingState.Following(connected = true), guest.sharing)
        guest.network.mute = true
        guest.play { endTurn(BEN) }
        guest.untilSharing<SharingState.Following> { it.connected && it.waiting }
        guest.untilCutOff()
        assertTrue("may or may not" in assertNotNull(guest.shown.problem))
    }

    @Test
    fun `a device that reads nothing holds up nobody`() = evening {
        val host = player()
        val code = host.share()
        host.stranger(code).send(Hello(PROTOCOL).encode())
        host.untilSharing<SharingState.Hosting> { it.guests == 1 }
        val guest = player()
        guest.join(host, code)
        // More than the system keeps for a connection that is not read from.
        val notes = List(150) { "$it".padEnd(100_000, 'x') }
        for (some in notes.chunked(10)) {
            some.forEach { note -> host.play { listOf(NoteSet(ANNA, note)) } }
            guest.until { state -> state.sheets == host.shown.game.sheets }
        }
        assertSame(host, guest)
    }

    @Test
    fun `a device that sends nonsense is cut off, and the game goes on`() = evening {
        val host = player()
        val link = host.stranger(host.share())
        link.send(Hello(PROTOCOL).encode())
        host.untilSharing<SharingState.Hosting> { it.guests == 1 }
        link.send(secureRandom(1_000))
        host.untilSharing<SharingState.Hosting> { it.guests == 0 }
        host.play { endTurn(SeatId(0)) }
        assertEquals(BEN, host.shown.game.activeSeat())
    }

    @Test
    fun `a host that comes back with another version is given up in words until the next start`() = evening {
        val (host, guest) = joinedPair()
        host.die()
        guest.untilCutOff()
        host.start(version = LINK_VERSION + 1)
        guest.untilSharing<SharingState.Following> { !it.trying }
        assertTrue("Update Orrery on this device" in assertNotNull(guest.shown.problem))
        guest.assertTakesNoActs()
        assertNotNull(host.untilSharing<SharingState.Hosting> { it.notice != null }.notice)
        val attempts = guest.network.attempts.get()
        guest.hide()
        guest.show()
        delay(500)
        assertEquals(attempts, guest.network.attempts.get())

        guest.die()
        guest.start(version = LINK_VERSION + 1)
        guest.untilConnected()
        assertSame(host, guest)
    }

    @Test
    fun `a host whose handshakes die halfway is not taken for one with another code`() = evening {
        val (host, guest) = joinedPair()
        host.die()
        guest.untilCutOff()
        host.start()
        host.network.failures.set(3)
        guest.untilConnected()
        assertEquals(0, host.network.failures.get())
        assertSame(host, guest)
    }

    @Test
    fun `joining by hand with another code leaves the game followed as before`() = evening {
        val (host, guest) = joinedPair()
        host.app.sharing.stop()
        guest.untilCutOff()
        val said = guest.shown.problem
        guest.app.sharing.join("127.0.0.1:1", "0000-0000")
        guest.untilSharing<SharingState.Following> { it.problem != null }
        assertEquals(said, guest.shown.problem)
        host.shareOpenGame()
        guest.untilConnected()
        assertSame(host, guest)
    }

    @Test
    fun `a game is not joined when it cannot be written down that it is another device's`() = evening {
        val host = player()
        val guest = player()
        val code = host.share()
        guest.device.blockSharingFile()
        guest.app.sharing.join(host.address, code)
        assertTrue("could not save" in assertNotNull(guest.untilSharing<SharingState.Alone>().problem))
        assertEquals(emptyList(), guest.app.savedGames())
    }

    @Test
    fun `a new code shuts out who does not get it, also after a restart`() = evening {
        val (host, guest) = joinedPair()
        val old = assertIs<SharingState.Hosting>(host.sharing).code
        host.app.sharing.newCode()
        val code = host.untilSharing<SharingState.Hosting> { it.code != old }.code
        guest.untilCutOff()
        val attempts = guest.network.attempts.get()
        while (guest.network.attempts.get() < attempts + 3) delay(5)
        // It is not that the host has stopped, and taking its place would leave two games.
        val said = assertNotNull(guest.shown.problem)
        assertTrue("new code" in said && "stopped" !in said, said)
        assertFalse(assertIs<SharingState.Following>(guest.sharing).canTakeOver)
        guest.assertTakesNoActs()
        assertNull(host.shown.problem, "whoever it shut out is not missed")
        host.play { endTurn(ANNA) }
        host.die()
        host.start()
        assertEquals(code, host.untilSharing<SharingState.Hosting>().code)
        assertFalse(assertIs<SharingState.Following>(guest.sharing).connected)
        guest.join(host, code)
        assertSame(host, guest)
    }

    @Test
    fun `a host that is gone is no longer said to be there`() = evening {
        val (host, guest) = joinedPair()
        val old = assertIs<SharingState.Hosting>(host.sharing).code
        // Not there to hear of the new code.
        guest.away()
        guest.untilCutOff()
        host.app.sharing.newCode()
        host.untilSharing<SharingState.Hosting> { it.code != old && it.addresses.isNotEmpty() }
        guest.back()
        guest.app.session.state.first { "does not let this one in" in it?.problem.orEmpty() }
        host.die()
        guest.app.session.state.first { "does not let this one in" !in it?.problem.orEmpty() }
        assertTrue("Not connected" in assertNotNull(guest.shown.problem))
        guest.assertTakesNoActs()
    }
}
