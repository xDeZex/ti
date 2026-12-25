package orrery.game.score

import kotlin.test.Test
import kotlin.test.assertEquals
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.CLEO
import orrery.testkit.Script
import orrery.testkit.eliminate
import orrery.testkit.game

private fun Script.order() = state.finalStandings().map { it.seat.id to it.points }

class FinalStandingsTest {
    private fun tied() = game(seats = 3) {
        points(ANNA, 4)
        points(BEN, 7)
        points(CLEO, 7)
    }

    @Test
    fun `with no winner it is the score's order, equals as they sit`() {
        val play = tied()
        assertEquals(listOf(BEN to 7, CLEO to 7, ANNA to 4), play.order())
        assertEquals(play.state.standings(), play.state.finalStandings())
    }

    @Test
    fun `the winner of a tie stands first`() {
        val play = tied()
        play.act { stopGame(CLEO) }
        assertEquals(listOf(CLEO to 7, BEN to 7, ANNA to 4), play.order())
    }

    @Test
    fun `a winner who does not lead stands first, and the rest keep their order`() {
        val play = tied()
        play.act { stopGame(ANNA) }
        assertEquals(listOf(ANNA to 4, BEN to 7, CLEO to 7), play.order())
    }

    @Test
    fun `an eliminated seat stays last`() {
        val play = tied()
        play.eliminate(BEN)
        play.act { stopGame(ANNA) }
        assertEquals(listOf(ANNA to 4, CLEO to 7, BEN to 7), play.order())
    }
}
