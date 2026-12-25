package orrery.app

import java.net.ServerSocket
import kotlin.concurrent.thread
import kotlin.random.Random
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
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import okio.Closeable
import okio.Path.Companion.toPath
import okio.buffer
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import orrery.app.platform.TcpNetwork
import orrery.app.platform.secureRandom
import orrery.game.SeatId
import orrery.game.clock.TimerRules
import orrery.game.clock.bank
import orrery.game.clock.changeBank
import orrery.game.clock.countdown
import orrery.game.clock.given
import orrery.game.clock.leaveOutAway
import orrery.game.clock.setTimer
import orrery.game.event.NoteSet
import orrery.game.log.Act
import orrery.game.log.Command
import orrery.game.round.activeSeat
import orrery.game.round.endTurn
import orrery.game.score.adjustPoints
import orrery.game.score.points
import orrery.store.Role
import orrery.store.isOwnVersion
import orrery.store.newGameId
import orrery.sync.Hello
import orrery.sync.JoinCode
import orrery.sync.LINK_VERSION
import orrery.sync.Link
import orrery.sync.PROTOCOL
import orrery.sync.encode
import orrery.sync.openAsGuest
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.CLEO
import orrery.testkit.game

private const val MINUTE = 60_000L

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

    private suspend fun Evening.joinedPair(): Pair<Player, Player> {
        val host = player()
        val guest = player()
        guest.join(host, host.share())
        return host to guest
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
        val copy = "/files/games/${guest.shown.id.value}.jsonl".toPath()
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
        guest.device.fileSystem.createDirectories("/files/sharing.json.tmp/in the way".toPath())
        guest.app.sharing.join(host.address, code)
        assertTrue("could not save" in assertNotNull(guest.untilSharing<SharingState.Alone>().problem))
        assertEquals(emptyList(), guest.app.savedGames())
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

    /** An evening on one network where devices see each other. */
    @Test
    fun `when the host is gone for good one takes over, and the others find it by themselves`() =
        seeingEachOther { air ->
            val host = player(on = air)
            val code = host.share()
            val (next, third) = List(2) { player(on = air) }
            next.device.clock.time -= 90_000
            next.join(host, code)
            third.join(host, code)
            while (next.app.clock.now() != host.app.clock.now()) yield()
            host.play { endTurn(ANNA) }
            listOf(next, third).forEach { player -> player.until { it.activeSeat() == BEN } }
            host.die()
            next.untilCutOff()
            next.assertTakesNoActs()

            next.app.sharing.takeOver()
            assertEquals(host.app.clock.now(), next.app.clock.now())
            assertEquals(Role.Hosts, next.member().role, "on the disk first")
            next.play { endTurn(BEN) }
            assertEquals(host.app.clock.now(), next.shown.log.records.last().at)
            assertEquals(code, next.untilSharing<SharingState.Hosting>().code)
            third.until { it.activeSeat() == CLEO }
            assertEquals(2, third.member().term)
            third.play { endTurn(CLEO) }
            listOf(next, third).forEach { player -> player.until { it.activeSeat() == ANNA } }
            assertSame(next, third)
            assertEquals(1, next.files.ids().size)
        }

    @Test
    fun `an old host that comes back gives way without a word, and what it misses comes`() = seeingEachOther { air ->
        val (old, next, third) = table(3, air)
        old.die()
        next.takeOver()
        next.play { endTurn(ANNA) }
        third.until { it.activeSeat() == BEN }

        old.start()
        old.untilSharing<SharingState.Hosting> { it.deserted }
        old.untilConnected()
        assertSame(next, old)
        assertNull(old.shown.problem)
        assertEquals(1, old.files.ids().size)
        assertEquals(next.member().host, old.member().host)
        assertEquals(Role.Follows, old.member().role)
        assertTrue(old.app.sharing.claims.value.asked, "it was the shared table, and stays so")
        old.play { endTurn(BEN) }
        old.until { it.activeSeat() == CLEO }
        third.until { it.activeSeat() == CLEO }
        assertSame(old, third)

        old.die()
        old.start()
        assertEquals(SharingState.Following(connected = false), old.sharing)
        old.untilConnected()
    }

    @Test
    fun `a last line that nobody received is kept when the old host gives way`() = seeingEachOther { air ->
        val (old, next) = table(2, air)
        next.die()
        old.play { adjustPoints(CLEO, 1) }
        old.die()
        next.start()
        next.takeOver()
        next.play { endTurn(ANNA) }

        old.start()
        val mine = old.lines()
        next.settle(here = true)
        old.untilConnected()
        assertSame(next, old)
        old.assertKept(mine)
        old.play { endTurn(BEN) }
        next.until { it.activeSeat() == CLEO }
        assertEquals(1, next.files.ids().size)
    }

    /** One was cut off for long and took over, while the table played on without it. */
    private suspend fun Evening.partedTable(air: Air): List<Player> {
        val (old, next, third) = table(3, air)
        next.away()
        next.takeOver()
        next.play { adjustPoints(CLEO, 1) }
        old.play { endTurn(ANNA) }
        third.until { it.activeSeat() == BEN }
        next.back()
        next.untilSharing<SharingState.Hosting> { it.parted }
        return listOf(old, next, third)
    }

    @Test
    fun `the game of a table that played on is not replaced before somebody says so`() = seeingEachOther { air ->
        val (old, next, third) = partedTable(air)
        delay(300)
        assertIs<SharingState.Hosting>(old.sharing)
        old.play { endTurn(BEN) }
        third.until { it.activeSeat() == CLEO }
        assertNull(old.shown.problem)
        val theirs = old.lines()

        next.settle(here = true)
        listOf(old, third).forEach { player ->
            player.untilSharing<SharingState.Following> { it.connected && player.member().term == 2 }
            assertSame(next, player)
            player.assertKept(theirs)
        }
        assertFalse(assertIs<SharingState.Hosting>(next.sharing).parted)
    }

    @Test
    fun `a table that comes back is asked about too where the new host only followed another that had taken over`() =
        seeingEachOther { air ->
            val (old, next, third) = table(3, air)
            old.away()
            next.takeOver()
            next.play { adjustPoints(CLEO, 1) }
            third.untilSharing<SharingState.Following> { it.connected && third.member().term == 2 }
            third.until { it == next.shown.game }
            next.die()
            third.takeOver()
            old.assertAskedAboutWhenBack(third)
        }

    @Test
    fun `who chose the table's game but never got it asks again when hosting once more`() = seeingEachOther { air ->
        val (old, next, third) = partedTable(air)
        third.die()
        old.away()
        next.settle(here = false)
        next.takeOver()
        old.assertAskedAboutWhenBack(next)
    }

    /** This one plays on alone for longer than [host] did, and is back. */
    private suspend fun Player.assertAskedAboutWhenBack(host: Player) {
        repeat(4) { play { adjustPoints(BEN, 1) } }
        val mine = lines()
        assertTrue(mine.size > host.lines().size)
        back()
        host.untilSharing<SharingState.Hosting> { it.parted }
        assertIs<SharingState.Hosting>(sharing)
        assertEquals(mine, lines())
        assertEquals(1, files.ids().size)
    }

    @Test
    fun `a device that took over can go back to the table, and keeps its own version`() = seeingEachOther { air ->
        val (old, next, third) = partedTable(air)
        val mine = next.lines()
        next.settle(here = false)
        next.untilConnected()
        assertSame(old, next)
        next.assertKept(mine)
        assertIs<SharingState.Hosting>(old.sharing)
        next.play { endTurn(BEN) }
        third.until { it.activeSeat() == CLEO }
        assertSame(old, third)
        assertEquals(1, old.files.ids().size)
    }

    @Test
    fun `the question which game goes on is still there after a restart, and gone with the other device`() =
        seeingEachOther { air ->
            val (old, next, third) = partedTable(air)
            next.die()
            next.start()
            next.untilSharing<SharingState.Hosting> { it.parted }
            third.die()
            old.die()
            next.untilSharing<SharingState.Hosting> { !it.parted }
        }

    @Test
    fun `of two that take over at once one goes on, and the other's version is kept`() = seeingEachOther { air ->
        val (old, one, other) = table(3, air)
        old.die()
        one.untilCutOff()
        other.untilCutOff()
        val both = listOf(one, other)
        both.forEach { it.app.sharing.takeOver() }
        one.play { adjustPoints(BEN, 1) }
        other.play { adjustPoints(CLEO, 2) }
        val lines = both.associateWith { it.lines() }
        val (follower, host) = both.sortedBy { it.member().host }
        host.settle(here = true)
        follower.untilConnected()
        host.untilSharing<SharingState.Hosting> { it.guests == 1 }
        assertSame(host, follower)
        assertEquals(lines[host], host.lines())
        follower.assertKept(lines.getValue(follower))

        old.start()
        old.untilConnected()
        assertSame(host, old)
    }

    @Test
    fun `a device that took over hosts again after its restart`() = seeingEachOther { air ->
        val (old, next, third) = table(3, air)
        old.die()
        next.takeOver()
        third.untilConnected()
        val before = next.member()
        next.die()
        third.untilCutOff()
        next.start()
        next.play { endTurn(ANNA) }
        third.until { it.activeSeat() == BEN }
        assertSame(next, third)
        assertEquals(before.copy(addresses = emptyList()), next.member().copy(addresses = emptyList()))
    }

    @Test
    fun `a process that dies between keeping its own version and taking the host's loses nothing`() =
        seeingEachOther { air ->
            val (old, next) = table(2, air)
            next.die()
            old.play { adjustPoints(CLEO, 1) }
            old.die()
            next.start()
            next.takeOver()
            next.play { adjustPoints(BEN, 1) }

            old.start()
            old.stuck = true
            next.settle(here = true)
            val id = old.shown.id
            val mine = old.lines()
            while (old.files.ids().size < 2) delay(5)
            assertEquals(mine, old.lines(id))
            old.die()
            old.stuck = false
            old.start()
            old.untilConnected()
            assertSame(next, old)
            old.assertKept(mine)
        }

    /**
     * The first of them hosts for the last one. The second took over from it and is gone, which the third knows, and has
     * told the first.
     */
    private suspend fun Evening.hostBesideALaterOne(): List<Player> {
        val host = player()
        val code = host.share()
        val (next, third, fourth) = List(3) { player().also { it.join(host, code) } }
        host.die()
        next.takeOver()
        third.untilCutOff()
        third.join(next, code)
        assertEquals(2, third.member().term)
        next.die()
        third.untilCutOff()
        host.start()
        fourth.untilConnected()
        third.network.ways[next.address] = host.address
        while (next.address !in host.network.tried) delay(5)
        return listOf(host, next, third, fourth)
    }

    @Test
    fun `a host that hears of a later one hosts on until that one answers`() = evening {
        val (host, next, third, fourth) = hostBesideALaterOne()
        delay(300)
        assertIs<SharingState.Hosting>(host.sharing)
        fourth.play { endTurn(ANNA) }
        fourth.until { it.activeSeat() == BEN }
        host.play { endTurn(BEN) }
        assertFalse(assertIs<SharingState.Following>(third.sharing).connected, "it goes back to no earlier host")
        assertEquals(2, third.member().term)

        third.network.ways.clear()
        next.start()
        host.untilConnected()
        assertEquals(next.member().host, host.member().host)
        listOf(third, fourth).forEach { player ->
            player.untilSharing<SharingState.Following> { it.connected && player.member().term == 2 }
            // What the first host had beyond the second comes to the others by way of the second.
            player.until { it.activeSeat() == CLEO }
            assertSame(next, player)
        }
        assertEquals(CLEO, next.shown.game.activeSeat())
        assertSame(next, host)
    }

    @Test
    fun `whoever asks for a host of before is told how to go back to it`() = evening {
        val (host, _, third, _) = hostBesideALaterOne()
        third.app.sharing.join(host.address, assertIs<SharingState.Hosting>(host.sharing).code)
        val problem = third.untilSharing<SharingState.Following> { it.problem != null }.problem.orEmpty()
        assertTrue("choose Leave" in problem, problem)
        third.app.sharing.leave()
        third.join(host, assertIs<SharingState.Hosting>(host.sharing).code)
        assertSame(host, third)
    }

    @Test
    fun `whoever goes on after two hosts does so after both, and a host that stopped brings what it has`() = evening {
        val (host, _, third) = hostBesideALaterOne()
        host.play { endTurn(ANNA) }
        third.takeOver()
        assertEquals(3, third.member().term)
        host.app.sharing.stop()
        host.join(third, third.member().code)
        assertSame(third, host)
        assertEquals(BEN, third.shown.game.activeSeat())
        assertEquals(1, host.files.ids().size)
    }

    private fun assertNothingKept(vararg players: Player) = players.forEach { assertEquals(1, it.files.ids().size) }

    @Test
    fun `what the table played while one device was cut off outlives its taking over`() = seeingEachOther { air ->
        val (old, next, third) = table(3, air)
        next.away()
        next.untilCutOff()
        old.play { endTurn(ANNA) }
        third.until { it.activeSeat() == BEN }
        third.play { endTurn(BEN) }
        third.until { it.activeSeat() == CLEO }
        next.takeOver()
        assertEquals(ANNA, next.shown.game.activeSeat())

        next.back()
        next.until { it.activeSeat() == CLEO }
        listOf(old, third).forEach { player ->
            player.untilSharing<SharingState.Following> { it.connected && player.member().term == 2 }
            assertSame(next, player)
            assertNull(player.shown.problem)
        }
        assertNothingKept(old, next, third)

        old.app.session.undo(seen = old.shown.log.records.size)
        third.until { it.activeSeat() == BEN }
        next.play { endTurn(BEN) }
        third.until { it.activeSeat() == CLEO }
        assertSame(next, third)
        val times = next.shown.log.records.map { it.at }
        assertEquals(times.sorted(), times)
    }

    @Test
    fun `whoever takes over one act behind another gets that act`() = seeingEachOther { air ->
        val (old, next, third) = table(3, air)
        next.die()
        old.play { endTurn(ANNA) }
        third.until { it.activeSeat() == BEN }
        old.die()
        next.start()
        next.takeOver()
        next.until { it.activeSeat() == BEN }
        third.untilConnected()
        assertSame(next, third)
        assertNothingKept(next, third)

        // The old host was as far as the third.
        old.start()
        old.untilConnected()
        assertSame(next, old)
        assertNothingKept(old)
    }

    @Test
    fun `of several that are further than the new host the furthest counts, and an act made meanwhile too`() =
        seeingEachOther { air ->
            val (old, next, third, fourth) = table(4, air)
            next.die()
            old.play { endTurn(ANNA) }
            third.until { it.activeSeat() == BEN }
            third.die()
            old.play { endTurn(BEN) }
            fourth.until { it.activeSeat() == CLEO }
            next.start()
            next.takeOver()
            third.start()
            // While its lines are on their way the old host is one still.
            repeat(6) {
                old.play { adjustPoints(CLEO, 1) }
                delay(5)
            }
            listOf(old, third, fourth).forEach { player ->
                player.untilSharing<SharingState.Following> { it.connected && player.member().term == 2 }
                player.until { it.points(CLEO) == 6 }
                assertSame(next, player)
            }
            assertNothingKept(old, next, third, fourth)
        }

    @Test
    fun `a joined device that is at home brings what it has when it joins by hand`() = evening {
        val host = player()
        val code = host.share()
        val (next, third) = List(2) { player().also { it.join(host, code) } }
        next.away()
        next.untilCutOff()
        host.play { endTurn(ANNA) }
        third.until { it.activeSeat() == BEN }
        host.die()
        third.untilCutOff()
        third.app.navigator.home()
        third.app.session.close()
        next.back()
        next.takeOver()
        third.join(next, code)
        assertSame(next, third)
        assertEquals(BEN, next.shown.game.activeSeat())
        assertNothingKept(third)
    }

    @Test
    fun `a new host that dies when it has taken what it lacked has it still`() = seeingEachOther { air ->
        val (old, next, third) = table(3, air)
        next.die()
        repeat(10) { old.play { adjustPoints(CLEO, 1) } }
        third.until { it.points(CLEO) == 10 }
        old.die()
        next.start()
        next.takeOver()
        next.until { it.points(CLEO) == 10 }
        next.die()
        third.die()
        third.start()
        next.start()
        assertEquals(10, next.shown.game.points(CLEO))
        third.untilConnected()
        assertSame(next, third)
        assertNothingKept(next, third)
    }

    @Test
    fun `a new host that cannot save what it lacks replaces nobody's longer game`() = seeingEachOther { air ->
        val (old, next, third) = table(3, air)
        next.die()
        old.play { endTurn(ANNA) }
        third.until { it.activeSeat() == BEN }
        old.die()
        next.start()
        next.full = true
        next.takeOver()
        next.untilTold()
        assertTrue("not saved" in assertNotNull(next.shown.problem))
        val asked = third.network.attempts.get()
        while (third.network.attempts.get() < asked + 3) delay(5)
        assertEquals(BEN, third.shown.game.activeSeat())
        third.assertTakesNoActs()
        assertNothingKept(third)

        next.full = false
        third.untilConnected()
        assertEquals(BEN, next.shown.game.activeSeat())
        assertSame(next, third)
    }

    @Test
    fun `lines that the new host cannot read stay with the device that has them`() = seeingEachOther { air ->
        val (old, next, third) = table(3, air)
        third.die()
        val file = "/files/games/${old.shown.id.value}.jsonl".toPath()
        third.device.fileSystem.appendingSink(file).buffer().use {
            it.writeUtf8("""{"t":"act","at":1800000000000,"events":[{"t":"ofALaterOrrery"}]}""" + "\n")
        }
        old.die()
        next.takeOver()
        third.start()
        val mine = third.lines()
        third.untilConnected()
        assertSame(next, third)
        assertFalse(next.shown.readOnly)
        val own = third.files.ids().single { it.isOwnVersion }
        assertEquals(mine.drop(1), third.lines(own).drop(1))
        third.play { endTurn(ANNA) }
        next.until { it.activeSeat() == BEN }
    }

    /** What is asked about the time without a host once a device brings an act made so long after the new host lost it. */
    private fun lostTimeAsked(after: Long, isAsked: Boolean) = seeingEachOther { air ->
        val (old, next, third) = table(3, air)
        next.away()
        next.untilCutOff()
        val lostAt = next.app.clock.now()
        listOf(old, next, third).forEach { it.device.clock.time += after }
        old.play { endTurn(ANNA) }
        third.until { it.activeSeat() == BEN }
        old.die()
        third.untilCutOff()
        listOf(next, third).forEach { it.device.clock.time += 5 * MINUTE }
        next.takeOver()
        next.app.sharing.askedForLost()
        next.back()
        next.until { it.activeSeat() == BEN }
        assertEquals(lostAt.takeIf { isAsked }, assertIs<SharingState.Hosting>(next.sharing).lostAt)
    }

    @Test
    fun `an act from before the host was lost puts the question about the lost time again`() =
        lostTimeAsked(after = 0, isAsked = true)

    @Test
    fun `a game that went on elsewhere was not without a host`() = lostTimeAsked(after = MINUTE, isAsked = false)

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
    fun `whoever takes over is to be asked about the time since the host was lost`() = seeingEachOther { air ->
        val (old, next) = table(2, air)
        next.device.clock.time += 60_000
        old.die()
        next.untilCutOff()
        val lostAt = next.app.clock.now()
        next.device.clock.time += 5 * 60_000
        next.die()
        next.start()
        next.takeOver()
        assertEquals(lostAt, assertIs<SharingState.Hosting>(next.sharing).lostAt)
        next.app.sharing.askedForLost()
        assertNull(assertIs<SharingState.Hosting>(next.sharing).lostAt)
    }

    @Test
    fun `the time is known too when another game was joined`() = evening {
        val (host, guest) = joinedPair()
        val followed = guest.shown.id
        val another = player()
        // Or the two games would have the same id.
        another.device.clock.time += MINUTE
        val code = another.share()
        val gone = guest.app.clock.now()
        guest.app.sharing.join(another.address, code)
        guest.app.session.state.first { it?.id == another.shown.id }
        guest.device.clock.time += 5 * MINUTE
        host.die()
        guest.app.openGame(followed)
        assertEquals(followed, guest.shown.id)
        assertEquals(gone, guest.member().lostAt)
    }

    @Test
    fun `the time is known too when the device itself let go of the host`() = evening {
        val (host, guest) = joinedPair()
        val followed = guest.shown.id
        fun assertLostAt(time: Long) {
            guest.app.sharing.takeOver()
            assertEquals(time, assertIs<SharingState.Hosting>(guest.sharing).lostAt)
        }
        val other = player()
        other.join(host, assertIs<SharingState.Hosting>(host.sharing).code)

        val disconnected = guest.app.clock.now()
        guest.app.sharing.quit()
        guest.device.clock.time += 5 * MINUTE
        host.die()
        guest.hide()
        yield()
        guest.show()
        guest.untilSharing<SharingState.Following> { it.canTakeOver }
        assertLostAt(disconnected)

        host.start()
        other.untilConnected()
        val left = other.app.clock.now()
        other.device.clock.time += MINUTE
        other.app.navigator.home()
        other.app.startGame(game(seats = 4).log.liveActs.first().events)
        other.device.clock.time += 5 * MINUTE
        host.die()
        other.app.openGame(followed)
        other.app.sharing.takeOver()
        assertEquals(left + MINUTE, assertIs<SharingState.Hosting>(other.sharing).lostAt)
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

    @Test
    fun `who plays here can be said while hosting is still starting`() = evening {
        val (host, guest) = joinedPair()
        host.die()
        guest.untilCutOff()
        guest.app.sharing.takeOver()
        guest.app.sharing.claim(setOf(BEN))
        // The door is open, and the key takes its time.
        while (guest.network.door == null) yield()
        guest.app.sharing.claim(setOf(CLEO))
        guest.untilSharing<SharingState.Hosting> { it.addresses.isNotEmpty() }
        assertEquals(listOf(CLEO), guest.member().claims)
        guest.untilClaims(Claims(mine = setOf(CLEO)))
    }

    @Test
    fun `sharing that stops without a trace on the disk says so`() = evening {
        val (host, guest) = joinedPair()
        host.device.fileSystem.createDirectories("/files/sharing.json.tmp/in the way".toPath())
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
    fun `taking over is offered once the host has been gone for long, and not again before that`() = evening {
        val host = player()
        val guest = player(gone = 300.milliseconds)
        guest.join(host, host.share())
        host.die()
        guest.untilCutOff()
        assertFalse(assertIs<SharingState.Following>(guest.sharing).offersTakeOver)
        guest.untilSharing<SharingState.Following> { it.offersTakeOver }
        // Joining by hand comes to nothing, and the offer stands.
        guest.app.sharing.join("127.0.0.1:1", "0000-0000")
        assertTrue(guest.untilSharing<SharingState.Following> { it.problem != null }.offersTakeOver)
        host.start()
        guest.untilConnected()
        host.die()
        guest.untilCutOff()
        assertFalse(assertIs<SharingState.Following>(guest.sharing).offersTakeOver)
        guest.untilSharing<SharingState.Following> { it.offersTakeOver }
    }

    @Test
    fun `nobody takes over while the host is there, or a game this Orrery cannot read`() = evening {
        val (host, guest) = joinedPair()
        guest.app.sharing.takeOver()
        assertEquals(SharingState.Following(connected = true), guest.sharing)
        assertEquals(Role.Follows, guest.member().role)
        host.die()
        guest.untilCutOff()
        guest.device.damageOpenGame()
        guest.app.sharing.takeOver()
        assertTrue("cannot read all of the game" in assertNotNull(guest.shown.problem))
        assertIs<SharingState.Following>(guest.sharing)
        assertEquals(Role.Follows, guest.member().role)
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

    private suspend fun Player.untilClaims(claims: Claims) {
        app.sharing.claims.first { it == claims }
    }

    @Test
    fun `who plays on a device is asked once, told to all, and still known after a restart`() = evening {
        val host = player()
        val guest = player()
        val other = player()
        val code = host.share()
        assertTrue(host.app.sharing.claims.value.asked)
        guest.join(host, code)
        other.join(host, code)
        guest.untilClaims(Claims(asked = false))
        guest.app.sharing.claim(setOf(BEN))
        host.app.sharing.claim(setOf(ANNA))
        guest.untilClaims(Claims(mine = setOf(BEN), elsewhere = setOf(ANNA)))
        host.untilClaims(Claims(mine = setOf(ANNA), elsewhere = setOf(BEN)))
        other.untilClaims(Claims(elsewhere = setOf(ANNA, BEN), asked = false))

        guest.die()
        host.untilClaims(Claims(mine = setOf(ANNA)))
        guest.start()
        guest.untilConnected()
        guest.untilClaims(Claims(mine = setOf(BEN), elsewhere = setOf(ANNA)))
        host.untilClaims(Claims(mine = setOf(ANNA), elsewhere = setOf(BEN)))
    }

    @Test
    fun `a host that restarts knows who plays on it, and hears the others again`() = evening {
        val host = player()
        val guest = player()
        guest.join(host, host.share())
        host.app.sharing.claim(setOf(ANNA))
        guest.app.sharing.claim(setOf(BEN, CLEO))
        host.untilClaims(Claims(mine = setOf(ANNA), elsewhere = setOf(BEN, CLEO)))
        host.die()
        guest.untilCutOff()
        guest.untilClaims(Claims(mine = setOf(BEN, CLEO)))
        host.start()
        host.untilClaims(Claims(mine = setOf(ANNA), elsewhere = setOf(BEN, CLEO)))
        guest.untilClaims(Claims(mine = setOf(BEN, CLEO), elsewhere = setOf(ANNA)))
    }

    @Test
    fun `whoever leaves and joins again is not asked again, and nobody is an answer`() = evening {
        val host = player()
        val guest = player()
        val code = host.share()
        guest.join(host, code)
        guest.untilClaims(Claims(asked = false))
        guest.app.sharing.claim(emptySet())
        guest.untilClaims(Claims())
        guest.app.sharing.leave()
        guest.join(host, code)
        guest.untilClaims(Claims())
        guest.app.sharing.claim(setOf(CLEO))
        guest.app.sharing.leave()
        // The game is its own now.
        guest.untilClaims(Claims())
        guest.join(host, code)
        guest.untilClaims(Claims(mine = setOf(CLEO)))
    }

    @Test
    fun `a claimed seat that the game does not have is nobody's`() = evening {
        val host = player()
        val guest = player()
        guest.join(host, host.share())
        guest.app.sharing.claim(setOf(BEN, SeatId(7)))
        host.app.sharing.claims.first { it.elsewhere.isNotEmpty() }
        assertEquals(setOf(BEN), host.app.sharing.claims.value.elsewhere)
        assertEquals(setOf(BEN), guest.app.sharing.claims.value.mine)
    }

    @Test
    fun `a device is called when its player's turn comes, until somebody else ends it`() = evening {
        val host = player()
        val guest = player()
        guest.join(host, host.share())
        guest.app.sharing.claim(setOf(BEN))
        host.untilClaims(Claims(elsewhere = setOf(BEN)))
        assertNull(guest.app.calls.value)
        host.play { endTurn(ANNA) }
        assertEquals("Ben: your turn", guest.app.calls.first { it != null }?.words)
        host.play { endTurn(BEN) }
        guest.app.calls.first { it == null }
        assertNull(host.app.calls.value, "nobody has claimed a seat there")
    }

    @Test
    fun `whoever hands the turn to a player of the same device is not called`() = evening {
        val host = player()
        val guest = player()
        guest.join(host, host.share())
        guest.app.sharing.claim(setOf(ANNA, BEN))
        host.untilClaims(Claims(elsewhere = setOf(ANNA, BEN)))
        val calls = mutableListOf<Call>()
        val listening = launchIn { guest.app.calls.collect { call -> call?.let(calls::add) } }
        guest.play { endTurn(ANNA) }
        guest.until { it.activeSeat() == BEN }
        guest.play { endTurn(BEN) }
        guest.until { it.activeSeat() == CLEO }
        host.play { endTurn(CLEO) }
        guest.app.calls.first { it != null }
        listening.cancel()
        // Anna may be called at the start as well: it is her turn when the seats are claimed.
        assertEquals(setOf("Anna: your turn"), calls.map { it.words }.toSet())
    }

    @Test
    fun `after a time without the host only what holds now calls`() = evening {
        val host = player()
        val guest = player()
        guest.join(host, host.share())
        guest.app.sharing.claim(setOf(BEN))
        host.untilClaims(Claims(elsewhere = setOf(BEN)))
        guest.die()
        host.untilClaims(Claims())
        repeat(4) { host.play { endTurn(activeSeat()!!) } }
        assertEquals(BEN, host.shown.game.activeSeat())
        guest.start()
        val calls = mutableListOf<Call>()
        val listening = launchIn { guest.app.calls.collect { call -> call?.let(calls::add) } }
        guest.untilConnected()
        guest.until { it.activeSeat() == BEN }
        guest.app.calls.first { it != null }
        listening.cancel()
        assertEquals(listOf("Ben: your turn"), calls.map { it.words })
    }

    /** Two devices in a game on the turn timer, the joined one's clock 90 seconds behind. */
    private suspend fun Evening.timedPair(): Pair<Player, Player> {
        val host = player()
        val guest = player()
        guest.device.clock.time -= 90_000
        val code = host.share()
        host.play { setTimer(TimerRules.Default) }
        guest.join(host, code)
        while (guest.app.clock.now() != host.app.clock.now()) yield()
        return host to guest
    }

    private val Player.countdown get() = assertNotNull(shown.game.countdown(app.clock.now()))
    private val Player.banks get() = listOf(ANNA, BEN, CLEO).map { shown.game.bank(it, app.clock.now()) }

    @Test
    fun `the timer shows the same on devices whose clocks differ, whoever acts`() = evening {
        val (host, guest) = timedPair()
        fun pass(millis: Long) = listOf(host, guest).forEach { it.device.clock.time += millis }
        pass(7 * MINUTE)
        assertEquals(8 * MINUTE, guest.countdown.left)
        assertEquals(host.countdown, guest.countdown)

        guest.play { endTurn(ANNA) }
        guest.until { it.activeSeat() == BEN }
        pass(16 * MINUTE)
        assertEquals(MINUTE, guest.countdown.over)
        assertEquals(host.countdown, guest.countdown)
        assertEquals(listOf<Long?>(8 * MINUTE, 0, 10 * MINUTE), guest.banks)
        assertEquals(host.banks, guest.banks)

        guest.die()
        guest.start()
        assertEquals(host.countdown, guest.countdown, "also before it is connected again")
        guest.untilConnected()
        assertEquals(host.countdown, guest.countdown)
        assertSame(host, guest)
    }

    @Test
    fun `time without a host that is left out costs nobody their bank, on any device`() = seeingEachOther { air ->
        val (old, next, third) = table(3, air)
        old.play { setTimer(TimerRules.Default) }
        old.play { endTurn(ANNA) }
        next.until { it.activeSeat() == BEN }
        third.until { it.activeSeat() == BEN }
        fun pass(millis: Long) = listOf(old, next, third).forEach { it.device.clock.time += millis }
        pass(2 * MINUTE)
        old.die()
        next.untilCutOff()
        pass(12 * MINUTE)
        next.takeOver()
        third.untilConnected()
        val lostAt = assertNotNull(assertIs<SharingState.Hosting>(next.sharing).lostAt)
        assertEquals(MINUTE, next.countdown.left)
        val lost = next.app.clock.now() - lostAt
        val act = next.shown.game.clock.lastAt
        next.play { leaveOutAway(lost, act) }
        third.until { it.clock.lastAt != act }
        for (player in listOf(next, third)) {
            assertEquals(3 * MINUTE, player.countdown.allowance)
            assertEquals(listOf<Long?>(10 * MINUTE, 10 * MINUTE, 10 * MINUTE), player.banks)
        }
    }

    @Test
    fun `two devices that give the same minute give one, and the slower one is told`() = evening {
        val (host, guest) = timedPair()
        val shown = guest.shown.game.given(BEN)
        val minute: Command = { changeBank(BEN, MINUTE, shown) }
        guest.play(minute)
        host.play(minute)
        guest.untilTold()
        assertTrue("somebody else was faster" in guest.shown.problem!!.lowercase())
        assertEquals(MINUTE, host.shown.game.given(BEN))

        val rules = guest.shown.game.clock.timer.rules!!
        val longer: Command = { setTimer(rules.copy(turn = rules.turn + MINUTE), from = rules) }
        host.play { endTurn(ANNA) }
        guest.until { it.activeSeat() == BEN }
        assertNull(guest.shown.problem)
        guest.play(longer)
        host.play(longer)
        guest.untilTold()
        assertEquals(6 * MINUTE, host.shown.game.clock.timer.rules!!.turn)
        assertSame(host, guest)
    }

    @Test
    fun `a second quick tap on a time of a joined device gives nothing more, and says so`() = evening {
        val (host, guest) = timedPair()
        val shown = guest.shown.game.given(BEN)
        repeat(2) { guest.play { changeBank(BEN, MINUTE, shown) } }
        guest.untilTold()
        assertTrue("only the first one counted" in guest.shown.problem!!)
        assertEquals(MINUTE, host.shown.game.given(BEN))
        assertSame(host, guest)
    }

    @Test
    fun `who plays where outlives the host, at the one that took over and at the old one that gives way`() =
        seeingEachOther { air ->
            val (old, next, third) = table(3, air)
            old.app.sharing.claim(setOf(ANNA))
            next.app.sharing.claim(setOf(BEN))
            third.app.sharing.claim(setOf(CLEO))
            next.untilClaims(Claims(mine = setOf(BEN), elsewhere = setOf(ANNA, CLEO)))
            old.die()
            next.takeOver()
            next.untilClaims(Claims(mine = setOf(BEN), elsewhere = setOf(CLEO)))
            third.untilClaims(Claims(mine = setOf(CLEO), elsewhere = setOf(BEN)))

            old.start()
            old.untilConnected()
            old.untilClaims(Claims(mine = setOf(ANNA), elsewhere = setOf(BEN, CLEO)))
            next.untilClaims(Claims(mine = setOf(BEN), elsewhere = setOf(ANNA, CLEO)))
            third.untilClaims(Claims(mine = setOf(CLEO), elsewhere = setOf(ANNA, BEN)))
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
    fun `hosting that fails after a takeover says so, and is tried again without anybody's doing`() = evening {
        val (host, guest) = joinedPair()
        host.die()
        guest.untilCutOff()
        val lostAt = guest.member().lostAt
        guest.device.clock.time += 5 * MINUTE
        guest.network.deaf.set(2)
        guest.app.sharing.takeOver()
        guest.untilTold()
        assertTrue("reaches nobody" in assertNotNull(guest.shown.problem))
        val hosting = guest.untilSharing<SharingState.Hosting> { it.addresses.isNotEmpty() }
        assertEquals(lostAt, hosting.lostAt)
        guest.app.session.state.first { it?.problem == null }
    }

    @Test
    fun `taking over is given up by stopping before the door is open`() = evening {
        val (host, guest) = joinedPair()
        host.die()
        guest.untilCutOff()
        guest.app.sharing.takeOver()
        guest.app.sharing.stop()
        assertEquals(SharingState.Alone(), guest.sharing)
        delay(300)
        assertEquals(SharingState.Alone(), guest.sharing)
        guest.play { endTurn(ANNA) }
        assertEquals(Role.None, guest.member().role)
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
