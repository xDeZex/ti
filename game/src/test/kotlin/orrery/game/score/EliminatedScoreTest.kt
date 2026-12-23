package orrery.game.score

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import orrery.catalog.GalacticEventId
import orrery.catalog.ObjectiveId
import orrery.catalog.VpSourceId
import orrery.game.SeatId
import orrery.game.event.PhaseEntered
import orrery.game.log.setEliminated
import orrery.game.round.Phase
import orrery.testkit.ANNA
import orrery.testkit.BASE_GAME
import orrery.testkit.BEN
import orrery.testkit.CLEO
import orrery.testkit.Script
import orrery.testkit.game

private val CORNER = ObjectiveId("corner")
private val CIVILIZED = BASE_GAME.copy(
    thundersEdge = true,
    galacticEvents = setOf(GalacticEventId("civilized_society")),
)

private fun Script.eliminate(seat: SeatId) = act { setEliminated(seat, true) }

private fun Script.enter(phase: Phase) = act { listOf(PhaseEntered(phase)) }

/** An eliminated seat keeps its points and can lose them, but it gets no more and does not win. */
class EliminatedScoreTest {
    @Test
    fun `at the target it is no contender, also in a tie`() {
        val play = game(seats = 3) {
            points(ANNA, 9)
            points(BEN, 9)
            enter(Phase.Status)
            points(ANNA, 1)
            eliminate(ANNA)
        }
        assertNull(play.state.contender())
        play.points(BEN, 1)
        assertEquals(BEN, play.state.contender())
        assertEquals(emptyList(), play.state.endGame(ANNA))
    }

    @Test
    fun `back in the game it has its old place in a tie, also in a phase that ended without it`() {
        val play = game(seats = 3) {
            points(ANNA, 9)
            points(BEN, 9)
            enter(Phase.Status)
            points(CLEO, 1)
            points(ANNA, 1)
            points(BEN, 1)
            eliminate(BEN)
            enter(Phase.Agenda)
            act { setEliminated(BEN, false) }
        }
        assertEquals(ANNA, play.state.contender())
    }

    @Test
    fun `where most points win it is not among those level`() {
        val play = game(seats = 3, ruleset = CIVILIZED) {
            points(ANNA, 10)
            points(BEN, 10)
            eliminate(ANNA)
            everyonePasses()
            enter(Phase.Agenda)
        }
        assertEquals(listOf(BEN), play.state.levelAtEnd().map { it.seat })
    }

    @Test
    fun `it stands last with its points`() {
        val play = game(seats = 3) {
            points(ANNA, 5)
            points(BEN, 2)
            eliminate(ANNA)
        }
        assertEquals(listOf(BEN to 2, CLEO to 0, ANNA to 5), play.state.standings().map { it.seat.id to it.points })
    }

    @Test
    fun `it gets no points and no secrets`() {
        val state = game(seats = 3) {
            reveal(CORNER)
            addPoints(ANNA, "sftt")
            points(BEN, 3)
            eliminate(BEN)
        }.state
        val given = listOf(
            state.adjustPoints(BEN, 1),
            state.toggleScore(BEN, CORNER),
            state.addPoints(BEN, VpSourceId("custodians")),
            state.transferPoint(state.ledger(ANNA).single().id, BEN),
            state.setSecretCount(BEN, 2),
        )
        assertEquals(emptyList(), given.flatten())
    }

    @Test
    fun `it can still lose what it has`() {
        val play = game(seats = 3) {
            reveal(CORNER)
            score(BEN, CORNER)
            addPoints(BEN, "sftt")
            points(BEN, 1)
            eliminate(BEN)
            score(BEN, CORNER)
            points(BEN, -1)
        }
        assertEquals(1, play.state.points(BEN))
        play.transfer(play.state.ledger(BEN).first { it.source is VpSource.Named }.id, ANNA)
        assertEquals(listOf(1, 0), listOf(ANNA, BEN).map(play.state::points))
    }
}
