package orrery.game.score

import kotlin.test.Test
import kotlin.test.assertEquals
import orrery.game.GrantId
import orrery.game.event.VpGranted
import orrery.game.event.VpRevoked
import orrery.game.log.fold
import orrery.game.log.summary
import orrery.testkit.BEN
import orrery.testkit.CATALOG
import orrery.testkit.Script
import orrery.testkit.game

/** What the last act is said to have done. */
private fun Script.said() = summary(fold(CATALOG, log.liveActs.dropLast(1)), log.liveActs.last())

private fun Script.grant(points: Int) = act { listOf(VpGranted(nextGrant(), BEN, VpSource.Manual(), points)) }

class VpSummaryTest {
    @Test
    fun `a minus on a clamped score is said as the one point the table sees`() {
        val play = game(seats = 3) {
            grant(13)
            points(BEN, -1)
        }
        assertEquals("Ben −1 VP", play.said())
    }

    @Test
    fun `a grant past the target is said as far as it shows`() {
        val play = game(seats = 3) {
            grant(9)
            grant(4)
        }
        assertEquals("Ben +1 VP", play.said())
    }

    @Test
    fun `a revoke is said as the change the table sees`() {
        val play = game(seats = 3) {
            grant(9)
            grant(4)
            act { listOf(VpRevoked(GrantId(2))) }
        }
        assertEquals("Ben −1 VP", play.said())
    }
}
