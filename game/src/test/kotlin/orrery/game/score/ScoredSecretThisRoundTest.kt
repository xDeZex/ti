package orrery.game.score

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import orrery.catalog.FactionId
import orrery.catalog.ObjectiveId
import orrery.game.event.PhaseEntered
import orrery.game.round.Phase
import orrery.game.setup.setFaction
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.game

private val SPY = ObjectiveId("fsn")
private val CORNER = ObjectiveId("corner")

class ScoredSecretThisRoundTest {
    @Test
    fun `it holds for the seat that scored a secret, until the next round`() {
        val play = game(seats = 3) {
            reveal(CORNER)
            score(BEN, CORNER)
        }
        assertFalse(play.state.scoredSecretThisRound(BEN))
        play.score(BEN, SPY)
        assertTrue(play.state.scoredSecretThisRound(BEN))
        assertFalse(play.state.scoredSecretThisRound(ANNA))
        play.act { listOf(PhaseEntered(Phase.Strategy)) }
        assertFalse(play.state.scoredSecretThisRound(BEN))
    }

    @Test
    fun `a plot card is not a secret scored`() {
        val play = game(seats = 3) {
            act { setFaction(ANNA, FactionId("firmament")) }
            score(BEN, SPY)
            score(ANNA, SPY)
        }
        assertFalse(play.state.scoredSecretThisRound(ANNA))
        assertTrue(play.state.scoredSecretThisRound(BEN))
    }
}
