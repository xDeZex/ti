package orrery.game.score

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import orrery.catalog.FactionId
import orrery.catalog.ObjectiveId
import orrery.game.SeatId
import orrery.game.log.setEliminated
import orrery.game.setup.setFaction
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.CLEO
import orrery.testkit.Script
import orrery.testkit.eliminate
import orrery.testkit.game

private val SPY = ObjectiveId("fsn")

private fun Script.faction(seat: SeatId, id: String) = act { setFaction(seat, FactionId(id)) }

/** Each secret card exists once, so one that is scored is not there for another seat to score. */
class TakenSecretTest {
    private fun Script.offered(seat: SeatId) = state.secretsToScore(seat).any { it.id == SPY }

    private fun Script.warned(seat: SeatId) = "secret-taken" in advice { toggleScore(seat, SPY) }

    @Test
    fun `a scored secret is offered to nobody`() {
        val play = game(seats = 3) { score(BEN, SPY) }
        assertFalse(play.offered(ANNA))
        assertFalse(play.offered(BEN))
        assertEquals(play.state.secretObjectives().size - 1, play.state.secretsToScore(ANNA).size)
    }

    @Test
    fun `it is offered again once taken back or undone`() {
        val play = game(seats = 3) { score(BEN, SPY) }
        play.score(BEN, SPY)
        assertTrue(play.offered(ANNA))
        play.score(BEN, SPY)
        play.undo()
        assertTrue(play.offered(ANNA))
    }

    @Test
    fun `the Firmament may score it, until it turns into the Obsidian`() {
        val play = game(seats = 3) {
            faction(ANNA, "firmament")
            score(BEN, SPY)
        }
        assertTrue(play.offered(ANNA))
        assertFalse(play.warned(ANNA))
        assertFalse(play.offered(CLEO))
        play.faction(ANNA, "obsidian")
        assertFalse(play.offered(ANNA))
        assertTrue(play.warned(ANNA))
    }

    @Test
    fun `an eliminated seat's secrets go back into the deck`() {
        val play = game(seats = 3) {
            score(BEN, SPY)
            eliminate(BEN)
        }
        assertTrue(play.offered(ANNA))
        assertFalse(play.warned(ANNA))
        play.act { setEliminated(BEN, false) }
        assertFalse(play.offered(ANNA))
    }
}
