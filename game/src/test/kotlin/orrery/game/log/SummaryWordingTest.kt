package orrery.game.log

import kotlin.test.Test
import kotlin.test.assertEquals
import orrery.game.round.Phase
import orrery.game.round.StatusStep
import orrery.game.round.finishStep
import orrery.testkit.CATALOG
import orrery.testkit.Script
import orrery.testkit.game

/** What Undo and the timeline say of an act. */
class SummaryWordingTest {
    @Test
    fun `everyone being done names the card`() {
        val play = game(seats = 3, startIn = Phase.Strategy) {
            pick(1, 3, 2, 4, 5, 6)
            startActionPhase()
            play(1)
            everyonesDone()
        }

        assertEquals("Everyone's done with Leadership", play.lastSummary())
    }

    @Test
    fun `the end of scoring is called what its button was`() {
        val play = game(seats = 3) {
            everyonePasses()
            act { finishStep(StatusStep.ScoreObjectives) }
        }

        assertEquals("Scoring done", play.lastSummary())
    }

    private fun Script.lastSummary() = log.liveActs.let { summary(fold(CATALOG, it.dropLast(1)), it.last()) }
}
