package orrery.game.round

import kotlin.test.Test
import kotlin.test.assertEquals
import orrery.testkit.ANNA
import orrery.testkit.game

class PlayableCardsTest {
    @Test
    fun `once a strategy card is played no other can be until the next turn`() {
        // Three seats hold two cards each: Anna has 1 and 4.
        val play = game(seats = 3, startIn = Phase.Strategy) {
            pick(1, 2, 3, 4, 5, 6)
            startActionPhase()
        }
        assertEquals(listOf(1, 4), play.state.playableCards(ANNA).map { it.initiative })

        play.play(1)
        play.everyonesDone()
        assertEquals(emptyList(), play.state.playableCards(ANNA))

        repeat(3) { play.endTurn() }
        assertEquals(listOf(4), play.state.playableCards(ANNA).map { it.initiative })
    }
}
