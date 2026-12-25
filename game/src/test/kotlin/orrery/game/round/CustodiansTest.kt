package orrery.game.round

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import orrery.catalog.VpSourceId
import orrery.game.score.addPoints
import orrery.game.score.custodiansTaken
import orrery.game.score.points
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.Script
import orrery.testkit.game

class CustodiansTest {
    private fun status(play: Script.() -> Unit = {}) = game(seats = 3) {
        everyonePasses()
        act { finishStep(StatusStep.ScoreObjectives) }
        play()
    }

    @Test
    fun `whoever takes the token gets its point, and the agenda phase follows in the same round`() {
        val play = status()
        val point = play.state.addPoints(BEN, VpSourceId("custodians"))
        assertEquals(point, play.state.takeCustodians(BEN).take(1), "the point is not the one Score gives")
        assertEquals(emptyList(), play.advice { takeCustodians(BEN) })
        play.act { takeCustodians(BEN) }
        assertEquals(1, play.state.points(BEN))
        assertEquals(Phase.Agenda, play.state.round.phase)
        assertEquals(1, play.state.round.number)
    }

    @Test
    fun `one undo takes back the point and the phase, and the steps are as they were`() {
        val play = status()
        val before = play.state
        play.act { takeCustodians(BEN) }
        assertEquals(Phase.Agenda, play.state.round.phase)
        play.undo()
        assertEquals(before.round, play.state.round)
        assertEquals(before.stepsToDo(), play.state.stepsToDo())
        assertFalse(play.state.custodiansTaken())
    }

    @Test
    fun `a token that is taken is not taken again`() {
        val play = status { addPoints(ANNA, "custodians") }
        assertEquals(emptyList(), play.state.takeCustodians(BEN))
        assertEquals(emptyList(), play.state.takeCustodians(ANNA))
    }

    @Test
    fun `it can be taken once the point given by mistake is removed`() {
        val play = status { addPoints(ANNA, "custodians") }
        play.lose(play.state.score.grants.single().id)
        play.act { takeCustodians(BEN) }
        assertTrue(play.state.custodiansTaken())
        assertEquals(Phase.Agenda, play.state.round.phase)
        assertEquals(listOf(0, 1), listOf(play.state.points(ANNA), play.state.points(BEN)))
    }

    @Test
    fun `only the status phase leads on with it`() {
        assertEquals(emptyList(), game(seats = 3).state.takeCustodians(ANNA))
    }
}
