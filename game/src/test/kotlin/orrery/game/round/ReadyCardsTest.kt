package orrery.game.round

import kotlin.test.Test
import kotlin.test.assertEquals
import orrery.catalog.PlanetId
import orrery.game.SeatId
import orrery.game.event.PhaseEntered
import orrery.game.event.StatusStepDone
import orrery.game.log.summary
import orrery.game.sheet.LeaderStatus
import orrery.game.sheet.factionGame
import orrery.game.sheet.leadersOf
import orrery.game.sheet.planetsOf
import orrery.game.sheet.setLeader
import orrery.game.sheet.setPlanetExhausted
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.Script

private val ARRETZE = PlanetId("arretze")

/** Anna plays the Hacan and Ben the Nomad; everyone has passed. */
class ReadyCardsTest {
    private fun status(play: Script.() -> Unit = {}) = factionGame().apply {
        act { listOf(PhaseEntered(Phase.Action)) }
        play()
        everyonePasses()
    }

    private fun Script.exhaust(seat: SeatId, planet: PlanetId) = act { setPlanetExhausted(seat, planet, true) }

    private fun Script.leader(seat: SeatId, index: Int, status: LeaderStatus) =
        act { setLeader(seat, leadersOf(seat)[index].leader.id, status) }

    private fun Script.leaders(seat: SeatId) = state.leadersOf(seat).map { it.status }

    private fun Script.exhaustedPlanets() =
        state.setup.seats.sumOf { seat -> state.planetsOf(seat.id).count { it.exhausted } }

    private fun Script.ready() = act { finishStep(StatusStep.ReadyCards) }

    /** A planet and an agent of each of two seats exhausted, and Anna's hero purged. */
    private fun spent() = status {
        exhaust(ANNA, ARRETZE)
        exhaust(BEN, state.planetsOf(BEN).first().planet.id)
        leader(ANNA, 0, LeaderStatus.Exhausted)
        leader(ANNA, 2, LeaderStatus.Purged)
        leader(BEN, 1, LeaderStatus.Exhausted)
    }

    private fun Script.assertReadied() {
        assertEquals(0, exhaustedPlanets())
        assertEquals(listOf(LeaderStatus.Ready, LeaderStatus.Locked, LeaderStatus.Purged), leaders(ANNA))
        assertEquals(
            listOf(
                LeaderStatus.Ready,
                LeaderStatus.Ready,
                LeaderStatus.Ready,
                LeaderStatus.Locked,
                LeaderStatus.Locked,
            ),
            leaders(BEN),
        )
    }

    @Test
    fun `the step readies every seat's planets and leaders in one act`() {
        val play = spent()
        val acts = play.log.liveActs.size

        play.ready()

        play.assertReadied()
        assertEquals(acts + 1, play.log.liveActs.size)
    }

    @Test
    fun `undo exhausts them all again and redo readies them`() {
        val play = spent()
        val before = play.state.sheets
        play.ready()

        play.undo()
        assertEquals(before, play.state.sheets)
        assertEquals(StatusStep.entries.toList(), play.state.stepsToDo())

        play.redo()
        play.assertReadied()
    }

    @Test
    fun `finishing with the step still open readies them too`() {
        val play = spent()
        val before = play.state.sheets

        play.finishStatus()
        play.assertReadied()

        play.undo()
        assertEquals(before, play.state.sheets)
        assertEquals(Phase.Status, play.state.round.phase)
    }

    @Test
    fun `finishing after the step leaves what was exhausted since`() {
        val play = status()
        play.ready()
        play.exhaust(ANNA, ARRETZE)

        play.finishStatus()

        assertEquals(1, play.exhaustedPlanets())
    }

    @Test
    fun `with nothing exhausted only the step or the phase is recorded`() {
        val play = status()
        assertEquals(
            listOf(StatusStepDone(StatusStep.ReadyCards)),
            play.state.finishStep(StatusStep.ReadyCards),
        )
        assertEquals(listOf(PhaseEntered(Phase.Strategy)), play.state.finishStatus())
    }

    @Test
    fun `the act is told by the step or the phase alone`() {
        val play = spent()
        val before = play.state

        play.ready()
        assertEquals("Ready exhausted cards", summary(before, play.log.liveActs.last()))

        play.undo()
        play.finishStatus()
        assertEquals("Round 2 began", summary(before, play.log.liveActs.last()))
    }

    @Test
    fun `the end of the agenda phase readies the planets voted with, and no leader`() {
        val play = status()
        play.act { listOf(PhaseEntered(Phase.Agenda)) }
        play.exhaust(ANNA, ARRETZE)
        play.leader(ANNA, 0, LeaderStatus.Exhausted)
        val before = play.state

        play.act { nextRound() }

        assertEquals(0, play.exhaustedPlanets())
        assertEquals(LeaderStatus.Exhausted, play.leaders(ANNA).first())
        assertEquals(Phase.Strategy, play.state.round.phase)
        assertEquals("Round 2 began", summary(before, play.log.liveActs.last()))

        play.undo()
        assertEquals(before.sheets, play.state.sheets)
        assertEquals(Phase.Agenda, play.state.round.phase)
    }

    @Test
    fun `readying one planet by hand still names it`() {
        val play = status { exhaust(ANNA, ARRETZE) }
        val before = play.state

        play.act { setPlanetExhausted(ANNA, ARRETZE, false) }

        assertEquals("Anna readied Arretze", summary(before, play.log.liveActs.last()))
    }
}
