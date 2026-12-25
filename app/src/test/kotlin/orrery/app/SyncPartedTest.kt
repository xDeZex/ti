package orrery.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.delay
import okio.buffer
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import orrery.game.round.activeSeat
import orrery.game.round.endTurn
import orrery.game.score.adjustPoints
import orrery.game.score.points
import orrery.store.isOwnVersion
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.CLEO

/** Tables that parted and lines that differ, on whole apps over real sockets, as in [SyncTest]. */
@RunWith(RobolectricTestRunner::class)
class SyncPartedTest {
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
        third.device.fileSystem.appendingSink(third.device.gameFile(old.shown.id)).buffer().use {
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
}
