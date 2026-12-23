package orrery.game.log

import kotlin.test.assertEquals
import org.junit.Test
import orrery.catalog.ObjectiveId
import orrery.game.score.isOver
import orrery.game.score.ledger
import orrery.game.score.points
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.CATALOG
import orrery.testkit.game

/** H1's acceptance line, on one scripted game from the first act to the winner. */
class FinishedGameTest {
    private val play = game(seats = 3) {
        reveal(ObjectiveId("corner"))
        score(BEN, ObjectiveId("corner"))
        endTurn()
        points(ANNA, 2)
        everyonePasses()
        nextRound()
        startActionPhase()
        points(BEN, 3)
        endGame(BEN)
    }

    @Test
    fun `it replays act by act to the same end`() {
        val acts = play.log.liveActs
        val replayed = acts.fold(GameState.initial(CATALOG)) { state, act -> state + act }

        assertEquals(true, replayed.isOver())
        assertEquals(play.state, replayed)
        assertEquals(acts.size, timeline(CATALOG, acts).size)
    }

    @Test
    fun `a rewind to any act and as many redos restore it`() {
        val end = play.state
        timeline(CATALOG, play.log.liveActs).filter { it.undoes > 0 }.forEach { entry ->
            play.undo(entry.undoes)
            repeat(entry.undoes) { play.redo() }
            assertEquals(end, play.state)
        }
    }

    @Test
    fun `the summary's totals are the ledger's`() {
        val summary = gameSummary(CATALOG, play.log.liveActs)

        play.state.setup.seats.forEach { seat ->
            val total = summary.sources.getValue(seat.id).sumOf { it.points }
            assertEquals(play.state.ledger(seat.id).sumOf { it.points }, total)
            assertEquals(play.state.points(seat.id), total)
            assertEquals(total, summary.rounds.last().points[seat.id])
        }
    }
}
