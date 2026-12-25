package orrery.app

import java.net.ServerSocket
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.yield
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import orrery.game.round.activeSeat
import orrery.game.round.endTurn
import orrery.store.Role
import orrery.testkit.ANNA
import orrery.testkit.BEN

/** Sharing out of sight, and the notification, on whole apps over real sockets, as in [SyncTest]. */
@RunWith(RobolectricTestRunner::class)
class SyncServiceTest {
    @Test
    fun `an update waits until nothing is shared or joined`() = evening {
        val host = player()
        val guest = player()
        val code = host.share()
        host.app.navigator.home()
        assertFalse(host.app.nothingOpen, "hosting")
        assertTrue(host.app.nothingOnScreen, "a tap on Install may close it")
        host.app.sharing.stop()
        assertTrue(host.app.nothingOpen)
        host.app.sharing.host()
        assertFalse(host.app.nothingOpen, "about to host")
        host.untilSharing<SharingState.Hosting>()

        assertTrue(guest.app.nothingOpen)
        guest.app.sharing.join(host.address, code)
        assertFalse(guest.app.nothingOpen, "joining")
        guest.untilSharing<SharingState.Following> { it.connected }
        guest.app.navigator.home()
        assertFalse(guest.app.nothingOpen, "following")
        guest.app.sharing.leave()
        assertTrue(guest.app.nothingOpen)
    }

    @Test
    fun `the notification's button stops a host's sharing and only disconnects a follower`() = evening {
        val host = player()
        val guest = player()
        guest.join(host, host.share())
        host.untilSharing<SharingState.Hosting> { it.guests == 1 }

        guest.app.sharing.quit()
        assertEquals(SharingState.Following(connected = false, trying = false, canTakeOver = false), guest.sharing)
        guest.assertTakesNoActs()
        host.untilSharing<SharingState.Hosting> { it.guests == 0 }
        assertEquals(Role.Follows, guest.member().role)

        // Out of sight and back.
        guest.hide()
        yield()
        guest.show()
        guest.untilConnected()

        host.app.sharing.quit()
        assertIs<SharingState.Alone>(host.sharing)
        guest.untilCutOff()
    }

    @Test
    fun `a follower that is kept running looks for its host out of sight`() = evening {
        val host = player()
        val guest = player()
        guest.join(host, host.share())
        guest.app.sharing.keep(true)
        guest.hide()
        host.app.sharing.stop()
        guest.untilCutOff()

        val before = guest.network.attempts.get()
        while (guest.network.attempts.get() < before + 2) delay(10)
        host.app.sharing.host()
        guest.untilConnected()
    }

    @Test
    fun `whoever takes over or makes a new code is kept running throughout`() = seeingEachOther { air ->
        val (old, next, third) = table(3, air)
        old.die()
        next.untilCutOff()
        third.untilCutOff()
        val ends = mutableListOf<SharingState>()
        val listening = launchIn { next.app.sharing.state.collect { if (keepFor(it) == null) ends += it } }
        next.takeOver()
        third.untilConnected()
        val code = assertIs<SharingState.Hosting>(next.sharing).code
        next.app.sharing.newCode()
        next.untilSharing<SharingState.Hosting> { it.code != code && it.addresses.isNotEmpty() }
        listening.cancel()
        assertEquals(emptyList(), ends)
    }

    @Test
    fun `whoever disconnected is not offered to take over, nor drawn to a new host, until the app is opened again`() =
        seeingEachOther { air ->
            val (old, next, third) = table(3, air)
            third.app.sharing.quit()
            val apart = third.sharing
            old.die()
            third.app.sharing.takeOver()
            assertEquals(apart, third.sharing)
            assertEquals(Role.Follows, third.member().role)
            next.takeOver()
            val attempts = third.network.attempts.get()
            delay(500)
            assertEquals(attempts, third.network.attempts.get())
            assertEquals(apart, third.sharing)
            third.hide()
            yield()
            third.show()
            third.untilConnected()
            assertEquals(2, third.member().term)
        }

    @Test
    fun `a follower that is kept running finds whoever took over out of sight`() = seeingEachOther { air ->
        val (old, next, third) = table(3, air)
        third.app.sharing.keep(true)
        third.hide()
        old.die()
        next.takeOver()
        next.play { endTurn(ANNA) }
        third.until { it.activeSeat() == BEN }
    }

    @Test
    fun `out of sight a follower waits longer after each attempt`() = evening {
        val (host, guest) = joinedPair()
        guest.app.sharing.keep(true)
        guest.hide()
        host.die()
        guest.untilCutOff()
        val before = guest.network.attempts.get()
        delay(1_500)
        // 20, 40, 80 and 160 ms, and then 300 each.
        assertTrue(guest.network.attempts.get() - before in 3..9, "${guest.network.attempts.get() - before} attempts")
        // Back in sight it does not sit out the rest of its wait.
        guest.show()
        val back = guest.network.attempts.get()
        delay(100)
        assertTrue(guest.network.attempts.get() > back)
    }

    @Test
    fun `the notification's button gives up a joining`() = evening {
        val guest = player()
        // It takes the connection and says nothing.
        val mute = ServerSocket(0)
        guest.app.sharing.join("127.0.0.1:${mute.localPort}", "0000-0000")
        guest.app.sharing.quit()
        assertEquals(SharingState.Alone(), guest.sharing)
        mute.close()
    }

    @Test
    fun `a hosted game that nothing keeps running lets nobody in, and is hosted again when it is seen`() =
        seeingEachOther { air ->
            val (host, guest) = table(2, air)
            val code = assertIs<SharingState.Hosting>(host.sharing).code
            host.app.sharing.keep(true)
            host.hide()
            yield()
            assertEquals(false, host.network.door?.closed)
            host.app.sharing.keep(false)
            assertEquals(true, host.network.door?.closed)
            assertEquals(emptyList(), air.hosts.value)
            assertIs<SharingState.Hosting>(host.sharing)
            assertEquals(Role.Hosts, host.member().role)
            guest.untilCutOff()
            delay(300)
            assertEquals(emptyList(), air.hosts.value)

            host.show()
            assertEquals(code, host.untilSharing<SharingState.Hosting> { it.addresses.isNotEmpty() }.code)
            guest.untilConnected()
            assertSame(host, guest)
        }

    @Test
    fun `the service ending while the app is seen closes nothing`() = evening {
        val (host, guest) = joinedPair()
        host.app.sharing.keep(true)
        host.app.sharing.keep(false)
        assertEquals(false, host.network.door?.closed)
        host.play { endTurn(ANNA) }
        guest.until { it.activeSeat() == BEN }
    }
}
