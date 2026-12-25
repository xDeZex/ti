package orrery.game.clock

import orrery.catalog.Catalog
import orrery.game.log.Act
import orrery.game.log.GameLog
import orrery.game.log.GameState
import orrery.game.log.Step
import orrery.game.log.plus

/**
 * The state [log] has come to. Its live acts alone would give the game and its clocks, but not the turn timer: that one
 * also counts the time to and from every undo and redo, so a game with a timer is played through record by record.
 */
internal fun replay(catalog: Catalog, log: GameLog): GameState {
    val initial = initial(catalog, log)
    if (log.records.none { it is Act && it.setsTimer }) return log.liveActs.fold(initial, GameState::plus)
    return Replay(initial).apply { log.history.forEach(::take) }.now
}

/** Before the first act of [log]. */
internal fun initial(catalog: Catalog, log: GameLog): GameState =
    GameState.initial(catalog).let { it.copy(clock = it.clock.copy(breaks = log.breaks)) }

/**
 * When undo gives the move back, its clock goes on from where it stood when the move passed on, and when redo passes it
 * on again, the next one from where it stood at the undo. Time itself is never given back: an act that moved nothing
 * leaves the running clock as it is, whether it is undone or done again.
 */
private class Replay(initial: GameState) {
    /**
     * The state right after a live act. [ran] is what its decision has to take on top of that state's timer, negative
     * to give time back; [off] is what the act left out of the decision before.
     */
    private class Live(val state: GameState, val off: Long, var ran: Long = 0) {
        val decision = state.deciding()
    }

    /**
     * An undone act: what its decision had [ran], whether that is the [same] one as before the act, what the act left
     * [off] and whether that stays out.
     */
    private class Withdrawn(val ran: Long, val same: Boolean, val off: Long, val keptOut: Boolean)

    private val live = mutableListOf(Live(initial, off = 0))
    private val withdrawn = mutableListOf<Withdrawn>()

    var now = initial
        private set

    fun take(step: Step) {
        when (step) {
            is Step.Done -> done(step.act)
            is Step.Undone -> repeat(step.acts) { undo(step.at, counted = step.counted && it == step.acts - 1) }
            is Step.Redone -> redo(step)
        }
    }

    /** The time up to [at] goes to the decision on top. */
    private fun passed(at: Long): Long = now.timerRuns(at).also { live.last().ran += it }

    private fun done(act: Act) {
        val passed = passed(act.at)
        now += act
        live += Live(now, off = act.events.leftOutMillis().coerceAtMost(passed))
        if (!act.isClockOnly) withdrawn.clear()
    }

    private fun undo(at: Long, counted: Boolean) {
        passed(at)
        val undone = live.removeAt(live.lastIndex)
        val before = live.last()
        val same = before.decision == undone.decision
        if (same) before.ran += undone.ran
        // Undoing just "Left out" means to count that time; a rewind past it does not.
        val keptOut = withdrawn.isNotEmpty() && !counted
        if (keptOut) before.ran -= undone.off
        withdrawn += Withdrawn(undone.ran, same, undone.off, keptOut)
        now = before.state.timed(before.ran, at)
    }

    private fun redo(step: Step.Redone) {
        passed(step.at)
        val redone = withdrawn.removeAt(withdrawn.lastIndex)
        val before = live.last()
        // Done again after an act of the clock, that act's state already holds what had merged into the one before.
        if (redone.same && !step.again) before.ran -= redone.ran
        if (redone.keptOut) before.ran += redone.off
        // Not before the act's own time, which a clock set back would have it take in once more.
        val after = before.state.timed(before.ran - redone.off, maxOf(step.at, step.act.at)) + step.act
        val again = redone.same && step.again
        live += Live(after, redone.off, if (again) 0 else redone.ran)
        now = after.timed(live.last().ran, step.at)
    }

    /** This state once its decision has taken [ran], with the timer's time taken in up to [at]. */
    private fun GameState.timed(ran: Long, at: Long): GameState = copy(
        clock = clock.copy(since = at, timer = clock.timer.adjusted(deciding(), ran).copy(latest = null)),
    )
}
