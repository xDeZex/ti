package orrery.game.score

import kotlin.test.Test
import kotlin.test.assertEquals
import orrery.catalog.ObjectiveId
import orrery.catalog.StrategyCardId
import orrery.game.SeatId
import orrery.game.event.GameEvent
import orrery.game.event.PhaseEntered
import orrery.game.event.VpGranted
import orrery.game.event.VpRevoked
import orrery.game.log.advise
import orrery.game.log.gameSummary
import orrery.game.round.Phase
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.CATALOG
import orrery.testkit.CLEO
import orrery.testkit.Script
import orrery.testkit.game
import orrery.testkit.scores

private val CORNER = ObjectiveId("corner")

/** An objective unticked for one seat and ticked for another, rounds after it was scored, keeps its round. */
class MovedObjectiveTest {
    private fun Script.nextRoundOf() {
        everyonePasses()
        nextRound()
    }

    /** Ben is ticked in the status phase of round 1; it is round 3 now, in its action phase. */
    private fun wrongly(seat: SeatId = BEN) = game(seats = 3) {
        reveal(CORNER)
        everyonePasses()
        score(seat, CORNER)
        nextRound()
        act { listOf(PhaseEntered(Phase.Action)) }
        nextRoundOf()
        act { listOf(PhaseEntered(Phase.Action)) }
    }

    private fun Script.roundsOf(seat: SeatId) = state.ledger(seat).map { it.round }

    private fun Script.byRound(seat: SeatId) = gameSummary(CATALOG, log).rounds.map { it.points[seat] }

    @Test
    fun `it counts for the round it was scored in, in the ledger and in the points by round`() {
        val play = wrongly()
        assertEquals(3, play.state.round.number)
        play.score(BEN, CORNER)
        play.score(CLEO, CORNER)

        assertEquals(listOf(0, 0, 1), play.scores())
        assertEquals(listOf(1), play.roundsOf(CLEO))
        assertEquals(listOf<Int?>(0, 0, 0), play.byRound(BEN))
        assertEquals(listOf<Int?>(1, 1, 1), play.byRound(CLEO))

        play.undo()
        assertEquals(emptyList(), play.roundsOf(CLEO))
        assertEquals(listOf<Int?>(1, 1, 0), play.byRound(BEN))
        play.redo()
        assertEquals(listOf(1), play.roundsOf(CLEO))
    }

    @Test
    fun `one unticked by a slip and ticked again keeps its round too`() {
        val play = wrongly()
        play.score(BEN, CORNER)
        play.score(BEN, CORNER)
        assertEquals(listOf(1), play.roundsOf(BEN))
        assertEquals(listOf<Int?>(1, 1, 1), play.byRound(BEN))
    }

    @Test
    fun `one scored in a turn after the untick is of its own round`() {
        val play = wrongly()
        play.score(BEN, CORNER)
        play.endTurn()
        play.score(CLEO, CORNER)
        assertEquals(listOf(3), play.roundsOf(CLEO))
        assertEquals(listOf<Int?>(1, 1, 0), play.byRound(BEN))
    }

    @Test
    fun `in the status phase, or while Imperial is played, a tick is a score of this round`() {
        val status = wrongly()
        status.everyonePasses()
        status.score(BEN, CORNER)
        status.score(CLEO, CORNER)
        assertEquals(listOf(3), status.roundsOf(CLEO))

        val imperial = game(seats = 3, startIn = Phase.Strategy) {
            reveal(CORNER)
            act { listOf(PhaseEntered(Phase.Status)) }
            score(BEN, CORNER)
            nextRound()
            pick(8, 1, 2)
            startActionPhase()
        }
        val holder = imperial.state.round.picks.getValue(StrategyCardId("imperial"))
        while (imperial.state.round.strategicAction == null) {
            val events = imperial.log.records.size
            imperial.play(8)
            if (imperial.log.records.size == events) imperial.endTurn()
        }
        assertEquals(holder, imperial.state.round.strategicAction?.seat)
        imperial.score(BEN, CORNER)
        imperial.score(CLEO, CORNER)
        assertEquals(listOf(2), imperial.roundsOf(CLEO))
    }

    @Test
    fun `another objective scored after an untick is of its own round`() {
        val other = ObjectiveId("develop")
        val play = wrongly()
        play.reveal(other)
        play.score(BEN, CORNER)
        play.score(CLEO, other)
        assertEquals(listOf(3), play.roundsOf(CLEO))
    }

    @Test
    fun `the tick asks nothing, and is worded as any other`() {
        val play = wrongly()
        play.score(BEN, CORNER)
        val events = play.state.toggleScore(CLEO, CORNER)
        assertEquals(emptyList(), advise(play.state, events))
        play.score(CLEO, CORNER)
        assertEquals("Cleo scored Corner the Market", play.told())
    }

    private fun Script.told() = orrery.game.log.timeline(CATALOG, log.liveActs).first().text

    @Test
    fun `only the tick that takes its place names a round`() {
        val play = wrongly()
        assertEquals(
            listOf<GameEvent>(VpRevoked(play.state.ledger(BEN).single().id)),
            play.state.toggleScore(BEN, CORNER),
        )
        play.score(BEN, CORNER)
        assertEquals(listOf<Int?>(1), play.state.toggleScore(CLEO, CORNER).map { (it as VpGranted).round })
        play.endTurn()
        assertEquals(listOf<Int?>(null), play.state.toggleScore(CLEO, CORNER).map { (it as VpGranted).round })
    }

    @Test
    fun `one put right twice still counts for the round it was scored in`() {
        val play = wrongly()
        play.score(BEN, CORNER)
        play.score(CLEO, CORNER)
        play.score(CLEO, CORNER)
        play.score(ANNA, CORNER)
        assertEquals(listOf(1), play.roundsOf(ANNA))
        assertEquals(listOf<Int?>(1, 1, 1), play.byRound(ANNA))
        assertEquals(listOf<Int?>(0, 0, 0), play.byRound(BEN))
        assertEquals(listOf<Int?>(0, 0, 0), play.byRound(CLEO))
    }

    @Test
    fun `a saved untick and tick without a round show what they showed`() {
        val play = wrongly()
        val source = VpSource.Objective(CORNER)
        play.act { listOf(VpRevoked(ledger(BEN).single().id)) }
        play.act { listOf(VpGranted(nextGrant(), ANNA, source, 1, capped = true)) }
        assertEquals(listOf(3), play.roundsOf(ANNA))
        assertEquals(listOf<Int?>(1, 1, 0), play.byRound(BEN))
        assertEquals(listOf<Int?>(0, 0, 1), play.byRound(ANNA))
    }

    @Test
    fun `a round that has not been counts as the one it is`() {
        val play = wrongly()
        val source = VpSource.Objective(CORNER)
        listOf(0, 9).forEach { round ->
            play.act { listOf(VpGranted(nextGrant(), ANNA, source, 1, capped = true, round = round)) }
        }
        assertEquals(listOf(3, 3), play.roundsOf(ANNA))
        assertEquals(listOf<Int?>(0, 0, 2), play.byRound(ANNA))
    }
}
