package orrery.game.score

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import orrery.game.log.setEliminated
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.CLEO
import orrery.testkit.game

class StopGameTest {
    private fun late() = game(seats = 3) {
        points(ANNA, 7)
        points(BEN, 8)
        points(CLEO, 6)
    }

    @Test
    fun `below the target the table names the winner, and reopening goes on where it was`() {
        val play = late()
        val before = play.state
        play.act { stopGame(BEN) }
        assertEquals(BEN, play.state.score.winner)
        assertEquals(8, play.state.points(BEN))

        play.act { reopenGame() }
        assertNull(play.state.score.winner)
        assertEquals(before.round, play.state.round)
    }

    @Test
    fun `the winner need not lead, as the tie break is the table's`() {
        val play = late()
        play.act { stopGame(CLEO) }
        assertEquals(CLEO, play.state.score.winner)
    }

    @Test
    fun `an eliminated player and a game that is over give nothing`() {
        val play = late()
        play.act { setEliminated(ANNA, true) }
        assertEquals(emptyList(), play.state.stopGame(ANNA))
        play.act { stopGame(BEN) }
        assertEquals(emptyList(), play.state.stopGame(CLEO))
    }
}
