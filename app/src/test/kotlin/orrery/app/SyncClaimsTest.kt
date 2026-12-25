package orrery.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.yield
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import orrery.game.SeatId
import orrery.game.clock.TimerRules
import orrery.game.clock.bank
import orrery.game.clock.changeBank
import orrery.game.clock.countdown
import orrery.game.clock.given
import orrery.game.clock.leaveOutAway
import orrery.game.clock.setTimer
import orrery.game.log.Command
import orrery.game.round.activeSeat
import orrery.game.round.endTurn
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.CLEO

private const val MINUTE = 60_000L

/** Who plays where, with calls and timers, on whole apps over real sockets, as in [SyncTest]. */
@RunWith(RobolectricTestRunner::class)
class SyncClaimsTest {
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
}
