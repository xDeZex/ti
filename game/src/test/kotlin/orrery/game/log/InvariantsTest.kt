package orrery.game.log

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import orrery.game.round.activeSeat
import orrery.game.score.points
import orrery.testkit.CATALOG
import orrery.testkit.randomGame

/** What holds in every game, however odd. */
class InvariantsTest {
    private val games = (1..200).map { seed -> randomGame(seed) }

    @Test
    fun `undo then redo gives the same state`() = games.forEach { play ->
        if (play.log.canUndo) {
            val before = play.state
            play.undo()
            play.redo()
            assertEquals(before, play.state)
        }
    }

    @Test
    fun `a score is the clamped sum of its live grants`() = games.forEach { play ->
        val state = play.state
        state.setup.seats.forEach { seat ->
            val sum = state.score.grants.filter { it.seat == seat.id }.sumOf { it.points }
            assertEquals(sum.coerceIn(0, 10), state.points(seat.id))
        }
    }

    @Test
    fun `the active seat is in the game and has not passed`() = games.forEach { play ->
        val state = play.state
        state.activeSeat()?.let {
            assertTrue(it in state.setup.seats.map { seat -> seat.id })
            assertTrue(it !in state.round.passed)
        }
    }

    @Test
    fun `words and advice never throw`() = games.forEach { play ->
        play.log.liveActs.forEachIndexed { index, act ->
            val before = fold(CATALOG, play.log.liveActs.take(index))
            advise(before, before.setup.ruleset, act.events)
            summary(before, act)
        }
    }

    @Test
    fun `a log without its first act folds too`() = games.forEach { play ->
        fold(CATALOG, play.log.liveActs.drop(1))
    }
}
