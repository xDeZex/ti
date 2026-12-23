package orrery.game.score

import kotlin.test.Test
import kotlin.test.assertEquals
import orrery.game.GrantId
import orrery.game.event.VpGranted
import orrery.game.event.VpRevoked
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.game

class PointsTest {
    @Test
    fun `points stay between zero and the target`() {
        val play = game(seats = 3) { points(BEN, 12) }
        assertEquals(10, play.state.points(BEN))
        play.points(BEN, 1)
        play.points(BEN, -1)
        assertEquals(9, play.state.points(BEN))
        play.points(ANNA, -1)
        assertEquals(0, play.state.points(ANNA))
        assertEquals(3, play.log.records.size)
    }

    @Test
    fun `one minus at the edge is one point, whatever was cut off`() {
        val play = game(seats = 3) {
            act { listOf(VpGranted(nextGrant(), BEN, VpSource.Manual(), 13)) }
            points(BEN, -1)
        }
        assertEquals(9, play.state.points(BEN))
    }

    @Test
    fun `a revoked grant stops counting and its id is not used again`() {
        val play = game(seats = 3) {
            points(BEN, 1)
            act { listOf(VpRevoked(GrantId(1))) }
            act { listOf(VpRevoked(GrantId(99))) }
            points(BEN, 2)
        }
        val left = play.state.score.grants.map { Triple(it.id, it.seat, it.points) }
        assertEquals(listOf(Triple(GrantId(2), BEN, 2)), left)
    }

    @Test
    fun `standings put the best first`() {
        val play = game(seats = 3) { points(BEN, 2) }
        assertEquals(listOf(BEN to 2, ANNA to 0), play.state.standings().take(2).map { it.seat.id to it.points })
    }
}
