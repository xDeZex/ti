package orrery.game.score

import kotlin.test.Test
import kotlin.test.assertEquals
import orrery.catalog.VpSourceId
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.game

private val MUTINY = VpSource.Named(VpSourceId("mutiny"))
private val RIDER = VpSource.Named(VpSourceId("imp_rider"))

class PointsFromTest {
    @Test
    fun `it adds up what one seat has from one source`() {
        val play = game(seats = 3) {
            addPoints(BEN, "sftt")
            repeat(2) { addPoints(BEN, "mutiny") }
            addPoints(ANNA, "mutiny", -1)
        }
        assertEquals(2, play.state.pointsFrom(BEN, MUTINY))
        assertEquals(-1, play.state.pointsFrom(ANNA, MUTINY))
        assertEquals(0, play.state.pointsFrom(BEN, RIDER))
    }

    @Test
    fun `a point taken back no longer counts`() {
        val play = game(seats = 3) { addPoints(BEN, "sftt") }
        val held = play.state.ledger(BEN).single()
        assertEquals(1, play.state.pointsFrom(BEN, held.source))
        play.lose(held.id)
        assertEquals(0, play.state.pointsFrom(BEN, held.source))
    }
}
