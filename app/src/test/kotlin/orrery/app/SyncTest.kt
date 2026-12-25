package orrery.app

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.delay
import kotlinx.coroutines.yield
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import orrery.game.log.Act
import orrery.game.log.Command
import orrery.game.round.activeSeat
import orrery.game.round.endTurn
import orrery.game.score.adjustPoints
import orrery.game.score.points
import orrery.store.newGameId
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.CLEO
import orrery.testkit.game

/**
 * Whole apps, each with its own files, joined over real sockets on the loopback. The test's own thread is the main
 * thread of all of them, so nothing they do comes between two lines of a test that do not wait.
 */
@RunWith(RobolectricTestRunner::class)
class SyncTest {
    @Test
    fun `a joined device shows the game, and a turn ended on either shows on both`() = evening {
        val host = player()
        val guest = player()
        val code = host.share()
        host.play { endTurn(ANNA) }
        guest.join(host, code.lowercase())
        assertEquals(Screen.Now, guest.app.navigator.current)
        assertSame(host, guest)
        host.untilSharing<SharingState.Hosting> { it.guests == 1 }

        host.play { endTurn(BEN) }
        assertEquals(CLEO, host.shown.game.activeSeat())
        guest.until { it.activeSeat() == CLEO }
        assertSame(host, guest)

        guest.play { endTurn(CLEO) }
        assertEquals(CLEO, guest.shown.game.activeSeat(), "not shown before the host has it")
        guest.until { it.activeSeat() == ANNA }
        assertEquals(ANNA, host.shown.game.activeSeat())
        assertSame(host, guest)
        assertNull(guest.shown.problem)
    }

    @Test
    fun `what one device does all others see`() = evening {
        val host = player()
        val code = host.share()
        val guests = List(3) { player().also { it.join(host, code) } }
        guests[0].play { endTurn(ANNA) }
        guests.forEach { guest ->
            guest.until { it.activeSeat() == BEN }
            assertSame(host, guest)
        }
        assertEquals(3, assertIs<SharingState.Hosting>(host.sharing).guests)
    }

    @Test
    fun `two End turn taps at once end one turn`() = evening {
        val host = player()
        val guest = player()
        guest.join(host, host.share())
        val end: Command = { endTurn(ANNA) }
        guest.play(end)
        host.play(end)
        guest.untilTold()
        assertEquals(BEN, guest.shown.game.activeSeat())
        assertEquals(2, host.shown.log.records.size)
        assertSame(host, guest)
        assertFalse(guest.shown.readOnly)
    }

    @Test
    fun `quick taps on a joined device all count`() = evening {
        val host = player()
        val guest = player()
        guest.join(host, host.share())
        repeat(3) { guest.play { adjustPoints(BEN, 1) } }
        guest.until { it.points(BEN) == 3 }
        assertSame(host, guest)
    }

    @Test
    fun `undo and redo from a joined device`() = evening {
        val host = player()
        val guest = player()
        guest.join(host, host.share())
        host.play { endTurn(ANNA) }
        guest.until { it.activeSeat() == BEN }
        guest.app.session.undo(seen = guest.shown.log.records.size)
        guest.until { it.activeSeat() == ANNA }
        assertSame(host, guest)
        assertEquals("Anna ended turn", guest.shown.redo)
        guest.app.session.redo(seen = guest.shown.log.records.size)
        guest.until { it.activeSeat() == BEN }
        assertSame(host, guest)
    }

    @Test
    fun `an undo that meets a newer act takes nothing back`() = evening {
        val host = player()
        val guest = player()
        guest.join(host, host.share())
        host.play { endTurn(ANNA) }
        guest.until { it.activeSeat() == BEN }
        host.play { endTurn(BEN) }
        guest.app.session.undo()
        guest.untilTold()
        assertEquals(CLEO, host.shown.game.activeSeat())
        assertTrue(host.shown.log.records.all { it is Act })
        assertSame(host, guest)
    }

    @Test
    fun `when the host stops the game takes no acts until it is left`() = evening {
        val host = player()
        val guest = player()
        guest.join(host, host.share())
        host.app.sharing.stop()
        assertEquals(SharingState.Alone(), host.sharing)
        guest.untilSharing<SharingState.Following> { !it.connected }
        assertTrue(guest.shown.readOnly)
        assertTrue("stopped sharing" in assertNotNull(guest.shown.problem))
        delay(500) // What the guest's leaving would be said in has come by then.
        assertNull(host.shown.problem, "stopping is not being cut off")
        guest.play { endTurn(ANNA) }
        guest.app.openGame(guest.shown.id)
        guest.play { endTurn(ANNA) }
        assertSame(host, guest)

        guest.app.sharing.leave()
        assertEquals(SharingState.Alone(), guest.sharing)
        guest.play { endTurn(ANNA) }
        assertEquals(BEN, guest.shown.game.activeSeat())
        assertEquals(ANNA, host.shown.game.activeSeat())
        host.play { endTurn(ANNA) }
        assertEquals(BEN, host.shown.game.activeSeat())
    }

    @Test
    fun `a device that joins again gets the lines it missed, from the open game and from home`() = evening {
        val host = player()
        val guest = player()
        val code = host.share()
        guest.join(host, code)
        host.app.sharing.stop()
        guest.untilSharing<SharingState.Following> { !it.connected }
        host.play { endTurn(ANNA) }
        assertEquals(code, host.shareOpenGame())
        guest.join(host, code)
        assertFalse(guest.shown.readOnly)
        assertEquals(BEN, guest.shown.game.activeSeat())
        assertSame(host, guest)

        guest.app.sharing.leave()
        guest.app.session.close()
        host.play { endTurn(BEN) }
        guest.join(host, code)
        assertSame(host, guest)
        guest.play { endTurn(CLEO) }
        guest.until { it.activeSeat() == ANNA }
        assertSame(host, guest)
    }

    @Test
    fun `a copy that was played on alone is kept beside the game that is joined again`() = evening {
        val host = player()
        val guest = player()
        val code = host.share()
        guest.join(host, code)
        guest.app.sharing.leave()
        guest.play { adjustPoints(CLEO, 1) }
        val mine = guest.lines()
        guest.join(host, code)
        assertSame(host, guest)
        guest.assertKept(mine)
        assertFalse(guest.shown.readOnly)
    }

    @Test
    fun `a joined device goes by the host's time, and no act is older than the one before`() = evening {
        val host = player()
        val guest = player()
        guest.device.clock.time -= 90_000
        assertEquals(guest.device.clock.time, guest.app.clock.now())
        guest.join(host, host.share())
        while (guest.app.clock.now() != host.app.clock.now()) yield()

        val before = host.shown.log.records.last().at
        host.device.clock.time -= 5_000
        guest.play { endTurn(ANNA) }
        guest.until { it.activeSeat() == BEN }
        assertEquals(before, guest.shown.log.records.last().at)
    }

    @Test
    fun `a tap on its way when the host stops is said to be uncertain`() = evening {
        val host = player()
        val guest = player()
        guest.join(host, host.share())
        guest.play { adjustPoints(BEN, 1) }
        guest.play { adjustPoints(BEN, 1) }
        host.app.sharing.stop()
        guest.untilSharing<SharingState.Following> { !it.connected }
        val problem = assertNotNull(guest.shown.problem)
        assertTrue("last 2 taps may or may not have counted" in problem, problem)
        assertEquals(0, host.shown.game.points(BEN))
    }

    @Test
    fun `a tap on its way when this device lets go of the host is said to be uncertain`() = evening {
        val (_, guest) = joinedPair()
        guest.play { adjustPoints(BEN, 1) }
        guest.app.sharing.quit()
        val problem = assertNotNull(guest.shown.problem)
        assertTrue("last tap may or may not have counted" in problem, problem)
    }

    @Test
    fun `a new game goes by the device's own clock, whatever was followed before`() = evening {
        val host = player()
        val guest = player()
        guest.device.clock.time -= 90_000
        guest.join(host, host.share())
        while (guest.app.clock.now() != host.app.clock.now()) yield()
        guest.app.navigator.home()
        assertNull(guest.app.startGame(game(seats = 4).log.liveActs.first().events))

        val own = guest.device.clock.time
        assertEquals(own, guest.shown.log.records.single().at)
        assertEquals(newGameId(own, Random(1)).value.substringBefore('-'), guest.shown.id.value.substringBefore('-'))
        assertEquals(own, guest.app.clock.now())
    }

    @Test
    fun `a device looks for its host now and then while it is seen, and at once when it comes back`() = evening {
        val (host, guest) = joinedPair()
        host.die()
        guest.untilCutOff()
        val before = guest.network.attempts.get()
        delay(600)
        assertTrue(guest.network.attempts.get() - before in 1..10)
        guest.hide()
        delay(300)
        val hidden = guest.network.attempts.get()
        delay(500)
        assertEquals(hidden, guest.network.attempts.get())
        host.start()
        host.untilSharing<SharingState.Hosting>()
        guest.show()
        guest.untilConnected()
        assertEquals(hidden + 1, guest.network.attempts.get())
    }

    @Test
    fun `whoever disconnected connects again when the app is opened, also after joining by hand came to nothing`() =
        evening {
            val (host, guest) = joinedPair()
            guest.app.sharing.quit()
            val apart = guest.sharing
            for ((address, code) in listOf("127.0.0.1:1" to "0000-0000", host.address to "no code")) {
                guest.app.sharing.join(address, code)
                assertNotNull(guest.untilSharing<SharingState.Following> { it.problem != null }.problem)
                assertEquals(apart, assertIs<SharingState.Following>(guest.sharing).copy(problem = null))
            }
            val attempts = guest.network.attempts.get()
            delay(300)
            assertEquals(attempts, guest.network.attempts.get())
            guest.hide()
            yield()
            guest.show()
            guest.untilConnected()
            assertSame(host, guest)
        }
}
