package orrery.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.yield
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import orrery.game.round.activeSeat
import orrery.game.round.endTurn
import orrery.store.Role
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.CLEO
import orrery.testkit.game

private const val MINUTE = 60_000L

/** Taking over from a host, on whole apps over real sockets, as in [SyncTest]. */
@RunWith(RobolectricTestRunner::class)
class SyncTakeoverTest {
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
}
