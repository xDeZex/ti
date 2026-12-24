package orrery.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import orrery.game.round.activeSeat
import orrery.game.round.endTurn

/** docs/SYNC.md: "A new host goes on with the offset it had, and never stamps earlier than the last record." */
@RunWith(RobolectricTestRunner::class)
class SyncFaultStampTest {
    private fun Player.endTurnNow() = play { endTurn(shown.game.activeSeat()!!) }

    @Test
    fun `a tap on a restarted host before it is hosting again is not stamped before the last one`() = evening {
        val host = player()
        val guest = player()
        guest.join(host, host.share())
        host.endTurnNow()
        val last = host.shown.log.records.last().at
        host.die()
        // Its clock was corrected while it was off.
        host.device.clock.time -= 60_000
        host.start()
        // The game is on the screen and takes taps; the door is not open yet.
        host.endTurnNow()
        val tapped = host.shown.log.records.last().at
        assertTrue(tapped >= last, "stamped ${last - tapped} ms before the last record")
    }

    @Test
    fun `such a tap does not keep the next host from taking what the old one has`() = seeingEachOther { air ->
        val (host, guest) = table(2, air)
        guest.away()
        guest.untilCutOff()
        host.endTurnNow()
        host.die()
        host.device.clock.time -= 60_000
        host.start()
        host.endTurnNow()
        val newest = host.lines()
        host.hide()
        host.die()
        guest.back()
        guest.takeOver()
        host.start()
        host.untilConnected()
        guest.untilSharing<SharingState.Hosting> { it.guests == 1 }
        assertEquals(newest, guest.lines(), "the new host has what the old one had beyond it: ${host.shown.problem}")
    }

    @Test
    fun `without the corrected clock the next host takes all of it`() = seeingEachOther { air ->
        val (host, guest) = table(2, air)
        guest.away()
        guest.untilCutOff()
        host.endTurnNow()
        host.die()
        host.start()
        host.endTurnNow()
        val newest = host.lines()
        host.hide()
        host.die()
        guest.back()
        guest.takeOver()
        host.start()
        host.untilConnected()
        guest.untilSharing<SharingState.Hosting> { it.guests == 1 }
        assertEquals(newest, guest.lines(), "the new host has what the old one had beyond it: ${host.shown.problem}")
    }
}
