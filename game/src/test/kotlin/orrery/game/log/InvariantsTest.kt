package orrery.game.log

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import orrery.game.event.VpGranted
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
    fun `a new grant moves the score by its points and stops at zero and the target`() {
        var seen = 0
        games.forEach { play ->
            var before = fold(CATALOG, emptyList())
            play.log.liveActs.flatMap { it.events }.forEach { event ->
                val after = before + Act(0, listOf(event))
                if (event is VpGranted && event.capped && after.score.grants.size > before.score.grants.size) {
                    val target = after.setup.ruleset.config.vpTarget
                    val moved = (before.points(event.seat) + event.points).coerceIn(0, target)
                    assertEquals(moved, after.points(event.seat))
                    seen++
                }
                before = after
            }
        }
        assertTrue(seen > 0)
    }

    @Test
    fun `with grants from before scores were capped a score is the clamped sum of the live ones`() {
        var seen = 0
        games.forEach { play ->
            val old = play.log.liveActs.map { act ->
                act.copy(events = act.events.map { if (it is VpGranted) it.copy(capped = false) else it })
            }
            val state = fold(CATALOG, old)
            state.setup.seats.forEach { seat ->
                val grants = state.score.grants.filter { it.seat == seat.id }
                val sum = grants.sumOf { it.points }.coerceIn(0, state.setup.ruleset.config.vpTarget)
                assertEquals(sum, state.points(seat.id))
                seen += grants.size
            }
        }
        assertTrue(seen > 0)
    }

    @Test
    fun `a score lies between zero and the target`() = games.forEach { play ->
        val state = play.state
        state.setup.seats.forEach { assertTrue(state.points(it.id) in 0..state.setup.ruleset.config.vpTarget) }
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
