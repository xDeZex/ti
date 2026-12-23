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

/** To Ben, as every command makes it. */
private fun granted(id: Int, points: Int) = VpGranted(GrantId(id), BEN, SOURCE, points, capped = true)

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
            listOf(granted(2, 4), granted(3, -20)),
            state.grants(listOf(change(BEN, 4), change(BEN, -20))),
        )
    }

    @Test
    fun `clamped changes count those before them and leave out what cannot move`() {
        val state = game(seats = 3) { points(BEN, 9) }.state
        assertEquals(
            listOf(granted(2, 1), granted(3, -1)),
            state.grants(listOf(change(BEN, 2), change(BEN, 1), change(ANNA, -1), change(BEN, -1)), clamp = true),
        )
    }

    @Test
    fun `a clamped change is recorded as the change the table sees`() {
        val state = game(seats = 3) { act { grants(listOf(change(BEN, 13))) } }.state
        assertEquals(
            listOf(granted(2, -1)),
            state.grants(listOf(change(BEN, -1)), clamp = true),
        )
    }

    @Test
    fun `an unknown seat is left out and takes no id`() {
        val state = game(seats = 3).state
        listOf(false, true).forEach { clamp ->
            assertEquals(
                listOf(granted(1, 1)),
                state.grants(listOf(change(SeatId(7), 1), change(BEN, 1)), clamp),
            )
        }
    }
}
