package orrery.game.round

import kotlin.test.Test
import kotlin.test.assertEquals
import orrery.game.SeatId
import orrery.game.event.VpGranted
import orrery.game.event.VpRevoked
import orrery.game.log.advise
import orrery.game.score.VpSource
import orrery.game.score.nextGrant
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.CLEO
import orrery.testkit.Script
import orrery.testkit.game

class StatusTest {
    private fun status(play: Script.() -> Unit = {}) = game(seats = 3) {
        repeat(3) { pass() }
        play()
    }

    private fun Script.done(step: StatusStep) = act { finishStep(step) }

    private fun Script.grant(seat: SeatId, source: VpSource) = act { listOf(VpGranted(nextGrant(), seat, source, 1)) }

    private fun Script.codes(next: Phase) = advise(state, state.setup.ruleset, state.finishStatus(next)).map { it.code }

    @Test
    fun `the steps are offered in the order of the rules`() {
        val expected = listOf(
            StatusStep.ScoreObjectives,
            StatusStep.RevealObjective,
            StatusStep.DrawActionCards,
            StatusStep.RemoveCommandTokens,
            StatusStep.GainCommandTokens,
            StatusStep.ReadyCards,
            StatusStep.RepairUnits,
            StatusStep.ReturnStrategyCards,
        )
        assertEquals(expected, status().state.stepsToDo())
    }

    @Test
    fun `steps may be done in any order`() {
        val play = status {
            done(StatusStep.RepairUnits)
            done(StatusStep.ScoreObjectives)
        }
        assertEquals(
            StatusStep.entries - StatusStep.RepairUnits - StatusStep.ScoreObjectives,
            play.state.stepsToDo(),
        )
        StatusStep.entries.reversed().forEach { play.done(it) }
        assertEquals(emptyList(), play.state.stepsToDo())
        assertEquals(Phase.Status, play.state.round.phase)
    }

    @Test
    fun `a step is done once`() {
        val play = status { done(StatusStep.ReadyCards) }
        val records = play.log.records.size
        play.done(StatusStep.ReadyCards)
        assertEquals(records, play.log.records.size)
    }

    @Test
    fun `there are no steps outside the status phase`() {
        val play = game(seats = 3) { done(StatusStep.RepairUnits) }
        assertEquals(emptyList(), play.state.stepsToDo())
        assertEquals(emptySet(), play.state.round.stepsDone)
    }

    @Test
    fun `the status phase can be finished early and the next one starts fresh`() {
        val play = status {
            done(StatusStep.ScoreObjectives)
            finishStatus()
        }
        assertEquals(Phase.Strategy, play.state.round.phase)
        assertEquals(2, play.state.round.number)
        play.startActionPhase()
        repeat(3) { play.pass() }
        assertEquals(StatusStep.entries.toList(), play.state.stepsToDo())
    }

    @Test
    fun `only the custodians point opens the agenda phase`() {
        val play = status {
            grant(ANNA, VpSource.Imperial)
            grant(BEN, VpSource.Manual())
        }
        assertEquals(Phase.Strategy, play.state.phaseAfterStatus())
        play.grant(CLEO, VpSource.Custodians)
        assertEquals(Phase.Agenda, play.state.phaseAfterStatus())
        play.finishStatus()
        assertEquals(Phase.Agenda, play.state.round.phase)
        assertEquals(1, play.state.round.number)
    }

    @Test
    fun `revoking the custodians point closes the agenda phase again`() {
        val play = status { grant(ANNA, VpSource.Custodians) }
        val grant = play.state.score.grants.single().id
        play.act { listOf(VpRevoked(grant)) }
        assertEquals(Phase.Strategy, play.state.phaseAfterStatus())
        play.finishStatus()
        assertEquals(Phase.Strategy, play.state.round.phase)
        assertEquals(2, play.state.round.number)
    }

    @Test
    fun `the agenda phase stays for every later round`() {
        val play = status {
            grant(ANNA, VpSource.Custodians)
            finishStatus()
            nextRound()
            startActionPhase()
            repeat(3) { pass() }
        }
        assertEquals(Phase.Agenda, play.state.phaseAfterStatus())
    }

    @Test
    fun `an agenda phase with the custodians still there is advised against`() {
        val play = status()
        assertEquals(listOf("custodians-there"), play.codes(Phase.Agenda))
        assertEquals(emptyList(), play.codes(Phase.Strategy))
    }

    @Test
    fun `skipping the agenda phase is advised against`() {
        val play = status { grant(ANNA, VpSource.Custodians) }
        assertEquals(listOf("agenda-skipped"), play.codes(Phase.Strategy))
        assertEquals(emptyList(), play.codes(Phase.Agenda))
    }

    @Test
    fun `starting the action phase with picks still to come is advised against`() {
        val play = game(seats = 3, startIn = Phase.Strategy)
        fun codes() = advise(play.state, play.state.setup.ruleset, play.state.startActionPhase()).map { it.code }
        assertEquals(emptyList(), codes())
        play.pick(1, 2, 3, 4, 5)
        assertEquals(listOf("picks-missing"), codes())
        play.pick(6)
        assertEquals(emptyList(), codes())
    }

    @Test
    fun `undo and redo cross every phase border`() {
        val play = game(seats = 3, startIn = Phase.Strategy) { pick(1, 2, 3, 4, 5, 6) }
        fun cross(to: Phase, step: Script.() -> Unit) {
            val before = play.state.round
            play.step()
            val after = play.state.round
            assertEquals(to, after.phase)
            play.undo()
            assertEquals(before, play.state.round)
            play.redo()
            assertEquals(after, play.state.round)
        }
        cross(Phase.Action) { startActionPhase() }
        play.pass()
        play.pass()
        cross(Phase.Status) { pass() }
        cross(Phase.Strategy) { finishStatus() }
        play.startActionPhase()
        repeat(3) { play.pass() }
        play.grant(ANNA, VpSource.Custodians)
        cross(Phase.Agenda) { finishStatus() }
        cross(Phase.Strategy) { nextRound() }
    }

    @Test
    fun `in the agenda phase the order is the speaker's again`() {
        val play = game(seats = 3, speaker = BEN, startIn = Phase.Strategy) {
            pick(6, 5, 1, 4, 3, 2)
            startActionPhase()
        }
        assertEquals(listOf(ANNA, CLEO, BEN), play.state.initiativeOrder())
        repeat(3) { play.pass() }
        assertEquals(listOf(ANNA, CLEO, BEN), play.state.initiativeOrder())
        play.grant(ANNA, VpSource.Custodians)
        play.finishStatus()
        assertEquals(listOf(BEN, CLEO, ANNA), play.state.initiativeOrder())
    }
}
