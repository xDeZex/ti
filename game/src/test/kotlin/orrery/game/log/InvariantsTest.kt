package orrery.game.log

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import orrery.game.clock.Countdown
import orrery.game.clock.countdown
import orrery.game.clock.deciding
import orrery.game.clock.timerAt
import orrery.game.event.VpGranted
import orrery.game.round.activeSeat
import orrery.game.score.points
import orrery.game.setup.isPlaying
import orrery.testkit.CATALOG
import orrery.testkit.SOAK
import orrery.testkit.randomGame

/** What holds in every game, however odd. */
class InvariantsTest {
    private val games = (1..if (SOAK) 1_000 else 200).map { seed -> randomGame(seed) }

    @Test
    fun `undo then redo gives the same state`() = games.forEach { play ->
        if (play.log.canUndo) {
            val before = play.state
            val at = play.now
            play.undo()
            val redone = play.now
            play.redo()
            // The turn timer has counted on in between. Its clock is where it was where the act had moved the game on;
            // where it had not, it has at most the second in between less, and never more.
            // A move that stays with its seat shares the bank with the one before, which the second in between goes to.
            val previous = fold(CATALOG, play.log.liveActs.dropLast(1)).deciding()
            val moved = previous != before.deciding() &&
                (before.deciding()?.seat == null || previous?.seat != before.deciding()?.seat)
            val had = before.countdown(at)
            val has = play.state.countdown(redone)
            assertEquals(had?.decision, has?.decision)
            if (had != null && has != null) {
                val taken = had.time() - has.time()
                assertTrue(if (moved) taken == 0L else taken in 0..redone - at, "$had then $has")
            }
            val clock = play.state.clock.copy(since = before.clock.since, timer = before.clock.timer)
            assertEquals(before, play.state.copy(clock = clock))
        }
    }

    @Test
    fun `acts undone and redone at the same moment change nothing in the timer`() {
        var seen = 0
        games.forEach { play ->
            val at = play.now
            val had = play.state.timerAt(at).copy(latest = null)
            (1..<play.log.liveActs.size).forEach { acts ->
                var log = play.log + Undo(at, acts)
                repeat(acts) { log += Redo(at) }
                assertEquals(had, fold(CATALOG, log).timerAt(at).copy(latest = null), "$acts acts")
                if (had.spent.isNotEmpty()) seen++
            }
        }
        assertTrue(seen > 0)
    }

    @Test
    fun `adding act by act gives what reading the whole log gives`() = games.forEach { play ->
        var log = GameLog()
        var state = fold(CATALOG, log)
        play.log.records.forEach { record ->
            log += record
            // As the session does it: an act is added, after an undo or redo the log is read again.
            state = if (record is Act) state + record else fold(CATALOG, log)
            assertEquals(fold(CATALOG, log), state)
        }
    }

    @Test
    fun `no bank and no time of a decision is ever negative`() {
        var seen = 0
        games.forEach { play ->
            var log = GameLog()
            play.log.records.forEach { record ->
                log += record
                val state = fold(CATALOG, log)
                val timer = state.clock.timer
                (timer.banks.values + timer.short.values).forEach { assertTrue(it >= 0) }
                timer.spent.values.forEach { assertTrue(it.own >= 0 && it.bank >= 0 && it.over >= 0) }
                state.countdown(record.at + 10_000)?.let {
                    assertTrue(it.allowance >= 0 && it.bank >= 0 && it.over >= 0)
                    seen++
                }
            }
        }
        assertTrue(seen > 0)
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
            advise(before, act.events)
            summary(before, act)
        }
    }

    @Test
    fun `a log without its first act folds too`() = games.forEach { play ->
        fold(CATALOG, play.log.liveActs.drop(1))
    }

    private fun Countdown.time() = allowance + bank - over
}
