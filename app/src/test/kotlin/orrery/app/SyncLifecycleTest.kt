package orrery.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.yield
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import orrery.game.round.activeSeat
import orrery.game.round.endTurn
import orrery.game.score.adjustPoints
import orrery.game.score.points
import orrery.store.Role
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.CLEO
import orrery.testkit.game

/** Stopping, restarting and resuming, on whole apps over real sockets, as in [SyncTest]. */
@RunWith(RobolectricTestRunner::class)
class SyncLifecycleTest {
    @Test
    fun `opening another game ends the sharing`() = evening {
        val host = player()
        val guest = player()
        val code = host.share()
        val first = host.shown.id
        guest.join(host, code)
        host.device.clock.time += 60_000
        host.app.navigator.home()
        host.app.startGame(game(seats = 4).log.liveActs.first().events)
        assertEquals(SharingState.Alone(), host.sharing)
        guest.untilSharing<SharingState.Following> { !it.connected }
        assertEquals(first, guest.shown.id)
        delay(500)
        assertNull(host.shown.problem, "the new game is not told of the other's guests")
    }

    @Test
    fun `a joined device that restarts shows the game without taking acts, and catches up by itself`() = evening {
        val host = player()
        val guest = player()
        guest.device.clock.time -= 90_000
        guest.join(host, host.share())
        while (guest.app.clock.now() != host.app.clock.now()) yield()
        guest.die()
        host.play { endTurn(ANNA) }

        guest.start()
        assertEquals(Screen.Now, guest.app.navigator.current)
        assertEquals(SharingState.Following(connected = false), guest.sharing)
        assertEquals(host.app.clock.now(), guest.app.clock.now())
        assertEquals(ANNA, guest.shown.game.activeSeat())
        assertTrue(guest.app.session.shared?.elsewhere == true, "asks the table nothing")
        guest.assertTakesNoActs()

        guest.untilConnected()
        assertSame(host, guest)
        assertNull(guest.shown.problem)
        guest.play { endTurn(BEN) }
        guest.until { it.activeSeat() == CLEO }
        assertSame(host, guest)
    }

    @Test
    fun `a followed game takes no acts where nothing can be shared`() = evening {
        val (host, guest) = joinedPair()
        guest.die()
        val app = guest.device.start()
        app.session.perform { endTurn(ANNA) }
        assertEquals(ANNA, assertNotNull(app.session.state.value).game.activeSeat())
        assertSame(host, guest)
    }

    @Test
    fun `a host that restarts is hosting again, and all find it by themselves`() = evening {
        val host = player()
        val code = host.share()
        val guests = List(2) { player().also { it.join(host, code) } }
        val port = host.network.port
        val before = host.member()
        host.die()
        guests.forEach {
            it.untilCutOff()
            it.assertTakesNoActs()
        }

        host.start()
        host.play { endTurn(ANNA) }
        assertEquals(code, host.untilSharing<SharingState.Hosting>().code)
        assertEquals(port, host.network.port)
        assertEquals(before, host.member())
        guests.forEach { it.untilConnected() }
        guests[0].play { endTurn(BEN) }
        guests.forEach { guest ->
            guest.until { it.activeSeat() == CLEO }
            assertSame(host, guest)
        }
    }

    @Test
    fun `both restart, the joined one first`() = evening {
        val (host, guest) = joinedPair()
        host.play { endTurn(ANNA) }
        guest.until { it.activeSeat() == BEN }
        host.die()
        guest.die()
        guest.start()
        while (guest.network.attempts.get() < 3) delay(5)
        guest.assertTakesNoActs()
        host.start()
        guest.untilConnected()
        guest.play { endTurn(BEN) }
        guest.until { it.activeSeat() == CLEO }
        assertSame(host, guest)
    }

    @Test
    fun `a tap on its way when the host dies stays mentioned until it is known whether it counted`() = evening {
        val (host, guest) = joinedPair()
        guest.play { adjustPoints(BEN, 1) }
        host.die()
        guest.untilCutOff()
        val said = assertNotNull(guest.shown.problem)
        assertTrue("last tap may or may not have counted" in said, said)
        val attempts = guest.network.attempts.get()
        while (guest.network.attempts.get() < attempts + 4) {
            assertEquals(said, guest.shown.problem)
            delay(5)
        }

        host.start()
        guest.untilConnected()
        assertNull(guest.shown.problem)
        assertTrue(guest.shown.game.points(BEN) in 0..1)
        assertSame(host, guest)
    }

    @Test
    fun `a tap on its way when the joined device dies counts once or not at all`() = evening {
        val (host, guest) = joinedPair()
        guest.play { adjustPoints(BEN, 1) }
        guest.die()
        guest.start()
        guest.untilConnected()
        assertTrue(guest.shown.game.points(BEN) in 0..1)
        assertSame(host, guest)
        guest.play { adjustPoints(CLEO, 1) }
        guest.until { it.points(CLEO) == 1 }
        assertSame(host, guest)
    }

    @Test
    fun `a host that stops and shares again is found, and nobody is taken away from another screen`() = evening {
        val (host, guest) = joinedPair()
        host.app.sharing.stop()
        guest.untilCutOff()
        val attempts = guest.network.attempts.get()
        while (guest.network.attempts.get() < attempts + 3) delay(5)
        assertTrue("stopped sharing" in assertNotNull(guest.shown.problem))
        guest.app.navigator.home()
        assertTrue(guest.app.nothingOpen, "a host that may never come back holds up no update")

        host.play { endTurn(ANNA) }
        host.shareOpenGame()
        guest.untilConnected()
        assertEquals(Screen.Home, guest.app.navigator.current)
        assertSame(host, guest)
    }

    @Test
    fun `a game followed before is followed again when it is opened`() = evening {
        val (host, guest) = joinedPair()
        val followed = guest.shown.id
        guest.app.navigator.home()
        guest.device.clock.time += 60_000
        assertNull(guest.app.startGame(game(seats = 4).log.liveActs.first().events))
        assertEquals(SharingState.Alone(), guest.sharing)
        guest.play { endTurn(ANNA) }
        assertEquals(BEN, guest.shown.game.activeSeat())
        host.untilSharing<SharingState.Hosting> { it.guests == 0 }
        host.play { endTurn(ANNA) }
        host.play { endTurn(BEN) }

        guest.app.openGame(followed)
        guest.assertTakesNoActs()
        guest.untilConnected()
        assertSame(host, guest)
        assertEquals(CLEO, guest.shown.game.activeSeat())
    }

    @Test
    fun `a host that comes back to its game hosts it again`() = evening {
        val (host, guest) = joinedPair()
        val shared = host.shown.id
        host.app.navigator.home()
        host.device.clock.time += 60_000
        host.app.startGame(game(seats = 4).log.liveActs.first().events)
        guest.untilCutOff()
        host.app.openGame(shared)
        guest.untilConnected()
        assertSame(host, guest)
    }

    @Test
    fun `after a crash a followed game opened from home is followed`() = evening {
        val (host, guest) = joinedPair()
        val id = guest.shown.id
        guest.die()
        guest.start(crashedAt = 1_000)
        assertNull(guest.app.session.state.value)
        assertEquals(SharingState.Alone(), guest.sharing)
        guest.app.openGame(id)
        guest.assertTakesNoActs()
        guest.untilConnected()
        assertSame(host, guest)
    }

    @Test
    fun `a followed game that is deleted is left, and followed again when it is brought back`() = evening {
        val (host, guest) = joinedPair()
        val id = guest.shown.id
        guest.app.navigator.home()
        guest.app.delete(id, Dispatchers.IO)
        assertEquals(SharingState.Alone(), guest.sharing)
        host.untilSharing<SharingState.Hosting> { it.guests == 0 }
        host.play { endTurn(ANNA) }

        guest.die()
        guest.start()
        assertTrue(guest.app.restore(id))
        guest.app.openGame(id)
        guest.assertTakesNoActs()
        guest.untilConnected()
        assertSame(host, guest)
    }

    @Test
    fun `a hosted game that is deleted is shared no more, and is again when it is brought back and opened`() = evening {
        val (host, guest) = joinedPair()
        val id = host.shown.id
        host.app.navigator.home()
        host.app.delete(id, Dispatchers.IO)
        assertEquals(SharingState.Alone(), host.sharing)
        guest.untilCutOff()

        assertTrue(host.app.restore(id))
        assertEquals(SharingState.Alone(), host.sharing)
        host.app.openGame(id)
        host.untilSharing<SharingState.Hosting>()
        guest.untilConnected()
        assertSame(host, guest)
    }

    @Test
    fun `a followed game replaced by a longer copy of the host's is still followed`() = evening {
        val (host, guest) = joinedPair()
        host.die()
        guest.untilCutOff()
        host.start()
        host.hide()
        host.play { endTurn(ANNA) }
        assertTrue(guest.app.replaceWithLonger(guest.shown.id, host.file()))
        assertEquals(BEN, guest.shown.game.activeSeat())
        guest.assertTakesNoActs()
        host.show()
        guest.untilConnected()
        assertSame(host, guest)
    }

    @Test
    fun `a followed game replaced by one that went another way is kept beside the host's`() = evening {
        val (host, guest) = joinedPair()
        val other = Device()
        val copy = other.gameFile(guest.shown.id)
        other.fileSystem.createDirectories(copy.parent!!)
        other.fileSystem.write(copy) { write(guest.file()) }
        other.start().apply {
            openGame(guest.shown.id)
            session.perform { adjustPoints(CLEO, 1) }
        }
        host.play { endTurn(ANNA) }
        host.app.sharing.stop()
        guest.untilCutOff()
        guest.die()
        guest.device.fileSystem.write(copy) { write(other.fileSystem.read(copy) { readByteString() }) }

        host.shareOpenGame()
        guest.start()
        val mine = guest.lines()
        guest.untilConnected()
        assertSame(host, guest)
        guest.assertKept(mine)
    }

    @Test
    fun `when it is no longer known what is shared, no game takes acts until somebody says so`() = evening {
        val (host, guest) = joinedPair()
        val code = assertIs<SharingState.Hosting>(host.sharing).code
        guest.die()
        guest.device.fileSystem.write(SHARING) { writeUtf8("{") }
        guest.start()
        val unknown = SharingState.Following(connected = false, trying = false, canTakeOver = false, unknown = true)
        assertEquals(unknown, guest.sharing)
        guest.app.sharing.claim(setOf(BEN))
        guest.app.sharing.takeOver()
        guest.assertTakesNoActs()
        guest.join(host, code)
        assertSame(host, guest)
        assertEquals(Role.Follows, guest.member().role)

        guest.die()
        guest.device.fileSystem.write(SHARING) { writeUtf8("") }
        guest.start()
        guest.app.sharing.leave()
        guest.play { endTurn(ANNA) }
        assertEquals(BEN, guest.shown.game.activeSeat())
        guest.die()
        guest.start()
        assertEquals(SharingState.Alone(), guest.sharing)
        guest.app.navigator.home()
        guest.device.clock.time += 60_000
        guest.app.startGame(game(seats = 4).log.liveActs.first().events)
        guest.die()
        guest.start()
        assertFalse(guest.shown.readOnly, "one started since is this device's own")
    }

    @Test
    fun `a device that leaves while it looks for its host is alone for good`() = evening {
        val (host, guest) = joinedPair()
        host.die()
        guest.untilCutOff()
        guest.app.sharing.leave()
        assertEquals(SharingState.Alone(), guest.sharing)
        guest.play { endTurn(ANNA) }
        guest.die()
        host.start()
        host.untilSharing<SharingState.Hosting>()
        guest.start()
        assertEquals(SharingState.Alone(), guest.sharing)
        guest.play { endTurn(BEN) }
        assertEquals(CLEO, guest.shown.game.activeSeat())
        delay(300)
        assertEquals(0, guest.network.attempts.get())
    }

    @Test
    fun `sharing that was stopped does not come back`() = evening {
        val host = player()
        host.share()
        host.app.sharing.stop()
        host.die()
        host.start()
        delay(300)
        assertEquals(SharingState.Alone(), host.sharing)
        assertNull(host.network.door)
    }

    @Test
    fun `a game that is not shared writes nothing down about sharing and opens no socket`() = evening {
        val alone = player()
        alone.app.startGame(game(seats = 3).log.liveActs.first().events)
        alone.play { endTurn(ANNA) }
        alone.die()
        alone.start()
        alone.play { endTurn(BEN) }
        delay(300)
        assertEquals(CLEO, alone.shown.game.activeSeat())
        assertFalse(alone.device.fileSystem.exists(SHARING))
        assertNull(alone.network.door)
        assertEquals(0, alone.network.attempts.get())
    }

    @Test
    fun `sharing that stops without a trace on the disk says so`() = evening {
        val (host, guest) = joinedPair()
        host.device.blockSharingFile()
        host.app.sharing.stop()
        val problem = assertNotNull(assertIs<SharingState.Alone>(host.sharing).problem)
        assertTrue("could not save" in problem, problem)
        assertEquals(problem, host.shown.problem)
        guest.untilCutOff()
        host.hide()
        host.show()
        delay(300)
        assertIs<SharingState.Alone>(host.sharing)
    }

    @Test
    fun `a host says when nobody is connected any more`() = evening {
        val host = player()
        val code = host.share()
        assertFalse(assertIs<SharingState.Hosting>(host.sharing).deserted)
        val guest = player()
        guest.join(host, code)
        host.untilSharing<SharingState.Hosting> { it.guests == 1 && !it.deserted }
        guest.die()
        host.untilSharing<SharingState.Hosting> { it.deserted }
        guest.start()
        host.untilSharing<SharingState.Hosting> { !it.deserted }
    }

    @Test
    fun `a host that is cut off says so in the game until the others are back, but not when they leave`() = evening {
        val (host, guest) = joinedPair()
        host.away()
        host.untilTold()
        assertTrue("cut off" in assertNotNull(host.shown.problem))
        host.back()
        guest.untilConnected()
        host.app.session.state.first { it?.problem == null }

        guest.app.sharing.leave()
        host.untilSharing<SharingState.Hosting> { it.deserted }
        assertNull(host.shown.problem)
    }

    @Test
    fun `a host that is cut off goes on saying so while it plays on, until somebody is back`() = evening {
        val (host, guest) = joinedPair()
        host.away()
        host.untilTold()
        host.play { endTurn(ANNA) }
        assertTrue("cut off" in assertNotNull(host.shown.problem), "after a turn")
        host.app.session.undo(seen = 0)
        assertTrue("moved on" in assertNotNull(host.shown.problem), "something else may be said meanwhile")
        host.app.session.undo()
        assertTrue("cut off" in assertNotNull(host.shown.problem), "after an undo, and after something else")
        host.play { endTurn(ANNA) }

        host.back()
        guest.untilConnected()
        host.app.session.state.first { it?.problem == null }
        host.play { endTurn(BEN) }
        assertNull(host.shown.problem)
    }

    @Test
    fun `a host that is cut off and stops sharing says so no more`() = evening {
        val (host, _) = joinedPair()
        host.away()
        host.untilTold()
        host.play { endTurn(ANNA) }
        host.app.sharing.stop()
        assertNull(host.shown.problem)
        host.play { endTurn(BEN) }
        assertNull(host.shown.problem)
    }
}
