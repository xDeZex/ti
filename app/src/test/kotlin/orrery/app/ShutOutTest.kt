package orrery.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.delay
import kotlinx.coroutines.yield
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import orrery.store.Role
import orrery.sync.LINK_VERSION

/** A device that the host has told of a new code, however its app comes to stand there again. */
@RunWith(RobolectricTestRunner::class)
class ShutOutTest {
    @Test
    fun `a new code still holds after a restart of the one it shut out`() = evening {
        val (host, guest) = joinedPair()
        val code = host.newCodeFor(guest)

        guest.die()
        guest.start()
        guest.assertShutOut()
        // Also once it has tried and been refused.
        guest.untilTried()
        guest.assertShutOut()

        guest.join(host, code)
        assertFalse(assertIs<SharingState.Following>(guest.sharing).newCode)
        assertSame(host, guest)
        // Having joined again, it may take the place of a host that is lost, also after a restart.
        host.die()
        guest.untilCutOff()
        guest.die()
        guest.start()
        assertTrue(assertIs<SharingState.Following>(guest.sharing).canTakeOver)
        guest.takeOver()
        assertEquals(Role.Hosts, guest.member().role)
    }

    @Test
    fun `a new code still holds after Disconnect`() = evening {
        val (host, guest) = joinedPair()
        host.newCodeFor(guest)

        guest.app.sharing.quit()
        assertFalse(assertIs<SharingState.Following>(guest.sharing).trying)
        guest.assertShutOut()
        guest.hide()
        yield()
        guest.show()
        guest.untilSharing<SharingState.Following> { it.trying }
        guest.assertShutOut()
    }

    @Test
    fun `a new code still holds when the host turns out to need an update`() = evening {
        val (host, guest) = joinedPair()
        host.newCodeFor(guest)

        host.die()
        host.start(version = LINK_VERSION + 1)
        guest.untilSharing<SharingState.Following> { !it.trying }
        assertFalse(assertIs<SharingState.Following>(guest.sharing).canTakeOver)
        assertTrue("Update" in assertNotNull(guest.shown.problem))
    }

    private suspend fun Evening.joinedPair(): Pair<Player, Player> {
        val host = player()
        val guest = player()
        guest.join(host, host.share())
        return host to guest
    }

    /** Gives the new code, of which [guest] has been told and no more. */
    private suspend fun Player.newCodeFor(guest: Player): String {
        val old = assertIs<SharingState.Hosting>(sharing).code
        app.sharing.newCode()
        val code = untilSharing<SharingState.Hosting> { it.code != old && it.addresses.isNotEmpty() }.code
        guest.untilSharing<SharingState.Following> { it.newCode }
        return code
    }

    private suspend fun Player.untilTried() {
        val attempts = network.attempts.get()
        while (network.attempts.get() < attempts + 3) delay(5)
    }

    private fun Player.assertShutOut() {
        val state = assertIs<SharingState.Following>(sharing)
        assertFalse(state.canTakeOver, "offered to host")
        assertTrue("new code: scan" in assertNotNull(shown.problem), shown.problem)
        app.sharing.takeOver()
        assertEquals(Role.Follows, member().role)
        assertTakesNoActs()
    }
}
