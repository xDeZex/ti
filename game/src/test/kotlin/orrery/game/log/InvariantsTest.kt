package orrery.game.log

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import orrery.game.round.activeSeat
import orrery.game.score.points
import orrery.game.setup.isPlaying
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
    fun `a rewind is the same as that many undos, all the way back`() = games.forEach { play ->
        val acts = play.log.liveActs.size - 1
        val single = (1..acts).runningFold(play.log) { log, _ -> log + Undo(0) }
        (0..acts).forEach { steps ->
            var rewound = play.log + Undo(0, steps)
            var stepped = single[steps]
            repeat(steps + 1) {
                assertEquals(stepped.liveActs, rewound.liveActs)
                assertEquals(stepped.redoable, rewound.redoable)
                rewound += Redo(0)
                stepped += Redo(0)
            }
        }
    }

    @Test
    fun `a score is the clamped sum of its live grants`() = games.forEach { play ->
        val state = play.state
        state.setup.seats.forEach { seat ->
            val sum = state.score.grants.filter { it.seat == seat.id }.sumOf { it.points }
            assertEquals(sum.coerceIn(0, state.setup.ruleset.config.vpTarget), state.points(seat.id))
        }
    }

    @Test
    fun `the active seat is still playing and has not passed`() = games.forEach { play ->
        val state = play.state
        state.activeSeat()?.let {
            assertTrue(state.isPlaying(it))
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
