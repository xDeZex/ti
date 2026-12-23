package orrery.game.score

import kotlin.test.Test
import kotlin.test.assertEquals
import orrery.game.GrantId
import orrery.game.SeatId
import orrery.game.event.VpGranted
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.game

private val SOURCE = VpSource.Custodians

private fun change(seat: SeatId, points: Int) = PointChange(seat, points, SOURCE)

class GrantsTest {
    @Test
    fun `two grants made from one state both count`() {
        val play = game(seats = 3) {
            points(ANNA, 1)
            act { grants(listOf(change(BEN, 1), change(BEN, 2))) }
        }
        assertEquals(3, play.state.points(BEN))
        assertEquals(listOf(1, 2, 3), play.state.score.grants.map { it.id.number })
    }

    @Test
    fun `without clamping the points are recorded as given`() {
        val state = game(seats = 3) { points(BEN, 9) }.state
        assertEquals(
            listOf(VpGranted(GrantId(2), BEN, SOURCE, 4), VpGranted(GrantId(3), BEN, SOURCE, -20)),
            state.grants(listOf(change(BEN, 4), change(BEN, -20))),
        )
    }

    @Test
    fun `clamped changes count those before them and leave out what cannot move`() {
        val state = game(seats = 3) { points(BEN, 9) }.state
        assertEquals(
            listOf(VpGranted(GrantId(2), BEN, SOURCE, 1), VpGranted(GrantId(3), BEN, SOURCE, -1)),
            state.grants(listOf(change(BEN, 2), change(BEN, 1), change(ANNA, -1), change(BEN, -1)), clamp = true),
        )
    }

    @Test
    fun `a clamped change is measured from the unclamped sum`() {
        val state = game(seats = 3) { act { grants(listOf(change(BEN, 13))) } }.state
        assertEquals(
            listOf(VpGranted(GrantId(2), BEN, SOURCE, -4)),
            state.grants(listOf(change(BEN, -1)), clamp = true),
        )
    }

    @Test
    fun `an unknown seat is left out and takes no id`() {
        val state = game(seats = 3).state
        listOf(false, true).forEach { clamp ->
            assertEquals(
                listOf(VpGranted(GrantId(1), BEN, SOURCE, 1)),
                state.grants(listOf(change(SeatId(7), 1), change(BEN, 1)), clamp),
            )
        }
    }
}
