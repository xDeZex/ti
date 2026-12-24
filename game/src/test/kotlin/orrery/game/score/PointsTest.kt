package orrery.game.score

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import orrery.catalog.ObjectiveId
import orrery.game.GrantId
import orrery.game.SeatId
import orrery.game.event.RulesetEdited
import orrery.game.event.VpGranted
import orrery.game.event.VpRevoked
import orrery.testkit.ANNA
import orrery.testkit.BASE_GAME
import orrery.testkit.BEN
import orrery.testkit.Script
import orrery.testkit.game

/** Worth two points. */
private val CONQUER = ObjectiveId("conquer")

/** As recorded before `capped`. */
private fun Script.old(seat: SeatId, points: Int) =
    act { listOf(VpGranted(nextGrant(), seat, VpSource.Manual(), points)) }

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
    fun `grants from before scores were capped add up past the edges`() {
        val play = game(seats = 3) {
            old(BEN, 13)
            old(BEN, -4)
            old(ANNA, -1)
            old(ANNA, 1)
        }
        assertEquals(listOf(0, 9), listOf(ANNA, BEN).map { play.state.points(it) })
        play.lose(GrantId(2))
        assertEquals(10, play.state.points(BEN))
        play.lose(GrantId(1))
        assertEquals(0, play.state.points(BEN))
        play.points(BEN, 1)
        assertEquals(1, play.state.points(BEN))
    }

    @Test
    fun `a new grant moves an old score from what it shows`() {
        val play = game(seats = 3) {
            old(BEN, 13)
            addPoints(BEN, "mutiny", -1)
            old(ANNA, -3)
            addPoints(ANNA, "custodians")
        }
        assertEquals(listOf(1, 9), listOf(ANNA, BEN).map { play.state.points(it) })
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

    @Test
    fun `a point lost at zero does not eat the next one`() {
        val play = game(seats = 3) {
            addPoints(BEN, "mutiny", -1)
            addPoints(BEN, "custodians")
        }
        assertEquals(1, play.state.points(BEN))
    }

    @Test
    fun `a card lost at zero does not eat the next point`() {
        val play = game(seats = 3) {
            addPoints(BEN, "sftt")
            addPoints(BEN, "mutiny", -1)
            lose(state.ledger(BEN).first().id)
        }
        assertEquals(0, play.state.points(BEN))
        play.addPoints(BEN, "custodians")
        assertEquals(1, play.state.points(BEN))
    }

    @Test
    fun `a card lost at the target costs its point, whatever was cut off before`() {
        val play = game(seats = 3) {
            points(BEN, 8)
            addPoints(BEN, "sftt")
            reveal(CONQUER)
            score(BEN, CONQUER)
        }
        assertEquals(10, play.state.points(BEN))
        val support = play.state.ledger(BEN)[1].id
        play.transfer(support, ANNA)
        assertEquals(listOf(1, 9), listOf(ANNA, BEN).map { play.state.points(it) })
        play.undo()
        play.lose(support)
        assertEquals(9, play.state.points(BEN))
    }

    @Test
    fun `a score taken back costs what it brought`() {
        val play = game(seats = 3) {
            points(BEN, 9)
            reveal(CONQUER)
            score(BEN, CONQUER)
            points(BEN, -1)
        }
        assertEquals(9, play.state.points(BEN))
        play.score(BEN, CONQUER)
        assertEquals(8, play.state.points(BEN))
    }

    @Test
    fun `a grant that moves nothing still counts as made`() {
        val play = game(seats = 3) {
            points(BEN, 10)
            addPoints(BEN, "custodians")
        }
        assertTrue(play.state.custodiansTaken())
        play.lose(play.state.ledger(BEN).last().id)
        assertEquals(10, play.state.points(BEN))
        assertFalse(play.state.custodiansTaken())
    }

    @Test
    fun `taking both rows back out of the ledger leaves no point`() {
        val play = game(seats = 3) {
            points(ANNA, 1)
            points(ANNA, -1)
        }
        val (up, down) = play.state.ledger(ANNA).map { it.id }
        play.lose(up)
        play.lose(down)
        assertEquals(emptyList(), play.state.ledger(ANNA))
        assertEquals(0, play.state.points(ANNA))
    }

    @Test
    fun `a saved game keeps the score its revocations gave it`() {
        val play = game(seats = 3) {
            points(ANNA, 1)
            points(ANNA, -1)
            act { listOf(VpRevoked(GrantId(1))) }
            act { listOf(VpRevoked(GrantId(2))) }
        }
        assertEquals(1, play.state.points(ANNA))
    }

    @Test
    fun `a target set lower and back loses nothing`() {
        val play = game(seats = 3) {
            points(BEN, 10)
            act { listOf(RulesetEdited(BASE_GAME.copy(vpTarget = 8))) }
        }
        assertEquals(8, play.state.points(BEN))
        play.addPoints(BEN, "imperial")
        play.act { listOf(RulesetEdited(BASE_GAME)) }
        assertEquals(10, play.state.points(BEN))
    }
}
