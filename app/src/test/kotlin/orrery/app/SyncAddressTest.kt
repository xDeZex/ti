package orrery.app

import java.net.ServerSocket
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import okio.Closeable
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import orrery.app.platform.TcpNetwork
import orrery.app.platform.secureRandom
import orrery.game.round.activeSeat
import orrery.game.round.endTurn
import orrery.sync.LINK_VERSION
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.CLEO

/** Addresses, links and finding the host, on whole apps over real sockets, as in [SyncTest]. */
@RunWith(RobolectricTestRunner::class)
class SyncAddressTest {
    @Test
    fun `two hosts on one machine have a port each`() = evening {
        val hosts = List(2) { player() }
        val codes = hosts.map { it.share() }
        hosts[1].play { endTurn(ANNA) }
        for ((host, code) in hosts zip codes) {
            val guest = player()
            guest.join(host, code)
            assertSame(host, guest)
        }
    }

    @Test
    fun `of several addresses the first that leads to the host is kept in front of those the host tells`() = evening {
        val host = player()
        val guest = player()
        val code = host.share()
        guest.network.ways["door:1"] = host.address
        guest.app.sharing.join(listOf("127.0.0.1:1", "nowhere:x", " door:1 "), code)
        guest.untilConnected()
        while (guest.member().addresses != listOf("door:1", host.address)) yield()

        guest.network.ways.clear()
        host.app.sharing.stop()
        guest.untilCutOff()
        host.shareOpenGame()
        guest.untilConnected()
        assertEquals(host.address, guest.member().addresses.first())
        assertSame(host, guest)
    }

    @Test
    fun `a host on another network keeps where it is now, for the hosts of before`() = evening {
        val host = player()
        host.share()
        host.network.moved = "10.0.0.9:1"
        host.app.sharing.refresh()
        host.untilSharing<SharingState.Hosting> { "10.0.0.9:1" in it.addresses }
        assertEquals("10.0.0.9:1", host.member().addresses.first())
    }

    /** Takes every connection, and says so slowly what it says that no read has to wait for long. */
    private class Tarpit : Closeable {
        private val socket = ServerSocket(0)
        val address = "127.0.0.1:${socket.localPort}"

        init {
            thread(isDaemon = true) {
                while (!socket.isClosed) {
                    val held = runCatching { socket.accept() }.getOrNull() ?: break
                    thread(isDaemon = true) {
                        runCatching {
                            held.outputStream.write("ORRY".toByteArray() + LINK_VERSION.toByte())
                            while (true) {
                                held.outputStream.write(64)
                                Thread.sleep(100)
                            }
                        }
                    }
                }
            }
        }

        override fun close() = socket.close()
    }

    @Test
    fun `an address that answers ever so slowly holds nobody up for longer than a handshake may take`() = evening {
        val host = player()
        val code = host.share()
        val guest = player(handshake = 500.milliseconds)
        Tarpit().use { tarpit ->
            guest.app.sharing.join(listOf(tarpit.address, host.address), code)
            withTimeout(4.seconds) { guest.untilConnected() }
        }
        assertSame(host, guest)
    }

    @Test
    fun `an old host that looks for the new one is not held up by a false one either`() = seeingEachOther { air ->
        val host = player(on = air, handshake = 500.milliseconds)
        val next = player(on = air)
        next.join(host, host.share())
        host.die()
        next.untilCutOff()
        Tarpit().use { tarpit ->
            val tag = NearbyTag.of(next.shown.id, secureRandom(8))
            air.hosts.value = listOf(NearbyHost("false", listOf(tarpit.address), tag)) + air.hosts.value
            next.takeOver()
            host.start()
            withTimeout(4.seconds) { host.untilConnected() }
        }
        assertSame(next, host)
    }

    @Test
    fun `the address that led to the host is tried before what the network says`() = seeingEachOther { air ->
        val (host, guest) = table(2, air)
        val known = guest.member().addresses.first()
        val tag = NearbyTag.of(host.shown.id, secureRandom(8))
        air.hosts.value = List(3) { NearbyHost("false$it", listOf("127.0.0.1:${it + 1}"), tag) } + air.hosts.value
        host.die()
        guest.untilCutOff()
        val before = guest.network.tried.size
        while (guest.network.tried.size < before + 2) delay(5)
        assertEquals(listOf(known, "127.0.0.1:1"), guest.network.tried.drop(before).take(2))
    }

    @Test
    fun `a host that comes back at another address is found`() = seeingEachOther { air ->
        val (host, guest) = table(2, air)
        val port = host.network.port
        host.die()
        val taken = assertNotNull(hold(port, patience = 5.seconds), "the old port is not free")
        host.start()
        guest.untilCutOff()
        guest.untilConnected()
        assertTrue(host.network.port != port)
        assertSame(host, guest)
        taken.close()
    }

    @Test
    fun `an announcement that leads nowhere keeps nobody from the host`() = seeingEachOther { air ->
        val (host, guest) = table(2, air)
        val tag = NearbyTag.of(host.shown.id, secureRandom(8))
        air.hosts.value += NearbyHost("false", listOf("127.0.0.1:1"), tag)
        host.play { endTurn(ANNA) }
        guest.until { it.activeSeat() == BEN }
        host.die()
        guest.untilCutOff()
        host.start()
        guest.untilConnected()
        assertSame(host, guest)
        assertIs<SharingState.Hosting>(host.sharing)
    }

    @Test
    fun `the link of a followed game that leads nowhere says so in the game`() = evening {
        val (host, guest) = joinedPair()
        val code = assertIs<SharingState.Hosting>(host.sharing).code
        host.die()
        guest.untilCutOff()
        guest.network.ways["192.168.1.20:47800"] = "127.0.0.1:1"
        guest.app.invite("orrery://join/1/${code.replace("-", "")}/192.168.1.20:47800")
        guest.app.session.state.first { "192.168.1.20" in it?.problem.orEmpty() }
        guest.assertTakesNoActs()
    }

    /** What a code opens that is not that of this game. */
    private fun other(code: String) = if (code == "0000-0000") "0000-0001" else "0000-0000"

    @Test
    fun `a connected device keeps its game until the other host has let it in`() = evening {
        val (host, guest) = joinedPair()
        val first = guest.shown.id
        val another = player()
        another.device.clock.time += 60_000
        val code = another.share()

        guest.app.sharing.join(another.address, other(code))
        assertEquals(SharingState.Following(connected = true, joining = true), guest.sharing)
        guest.play { endTurn(ANNA) }
        guest.until { it.activeSeat() == BEN }
        guest.untilSharing<SharingState.Following> { it.problem != null }
        assertEquals(first, guest.shown.id)
        assertFalse(guest.shown.readOnly)
        guest.play { endTurn(BEN) }
        guest.until { it.activeSeat() == CLEO }
        assertSame(host, guest)

        guest.app.sharing.join(another.address, code)
        guest.until { guest.shown.id == another.shown.id }
        assertEquals(SharingState.Following(connected = true), guest.sharing)
        assertSame(another, guest)
        host.untilSharing<SharingState.Hosting> { it.guests == 0 }
        guest.play { endTurn(ANNA) }
        another.until { it.activeSeat() == BEN }

        // The first one is followed again when it is opened.
        guest.app.openGame(first)
        guest.untilConnected()
        assertSame(host, guest)
    }

    @Test
    fun `joining that is given up leaves a game that is cut off as it was, and still looked for`() = evening {
        val (host, guest) = joinedPair()
        host.app.sharing.stop()
        guest.untilCutOff()
        val before = guest.sharing
        // It takes the connection and says nothing.
        val mute = ServerSocket(0)
        guest.app.sharing.join("127.0.0.1:${mute.localPort}", "0000-0000")
        assertEquals(SharingState.Following(connected = false, joining = true), guest.sharing)
        guest.app.sharing.cancelJoin()
        assertEquals(before, guest.sharing)
        host.shareOpenGame()
        guest.untilConnected()
        assertSame(host, guest)
        mute.close()
    }

    @Test
    fun `the link of the followed game shows it and ends nothing`() = evening {
        val (host, guest) = joinedPair()
        val code = assertIs<SharingState.Hosting>(host.sharing).code
        val link = "orrery://join/1/${code.replace("-", "")}/192.168.1.20:47800"
        guest.app.navigator.home()
        val attempts = guest.network.attempts.get()
        guest.app.invite(link)
        assertNull(guest.app.invitation)
        assertEquals(Screen.Now, guest.app.navigator.current)
        assertEquals(SharingState.Following(connected = true), guest.sharing)
        assertEquals(attempts, guest.network.attempts.get())
        assertEquals(1, assertIs<SharingState.Hosting>(host.sharing).guests)
    }

    @Test
    fun `the link of a followed game that is cut off tells where its host is now`() = evening {
        val (host, guest) = joinedPair()
        val code = assertIs<SharingState.Hosting>(host.sharing).code
        val taken = host.network.port
        host.die()
        guest.untilCutOff()
        val there = TcpNetwork().listen(taken)
        host.start()
        host.untilSharing<SharingState.Hosting> { it.addresses.isNotEmpty() }
        assertTrue(host.network.port != taken)
        guest.network.ways["192.168.1.20:47800"] = host.address
        guest.app.navigator.home()
        guest.app.invite("orrery://join/1/${code.replace("-", "")}/192.168.1.20:47800")
        assertNull(guest.app.invitation)
        assertEquals(Screen.Now, guest.app.navigator.current)
        guest.untilConnected()
        assertSame(host, guest)
        there.close()
    }
}
