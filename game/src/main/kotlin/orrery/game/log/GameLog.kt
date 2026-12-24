package orrery.game.log

import orrery.game.clock.Break
import orrery.game.clock.isClockOnly
import orrery.game.clock.leftOut
import orrery.game.clock.pause

/** What one record did to the live acts: added [Done.act], or withdrew or restored some. */
internal sealed interface Step {
    data class Done(val act: Act) : Step

    data class Undone(val at: Long, val acts: Int) : Step

    /** [act] is live again, at the time of the redo if it is [again] done, being overtaken by an act of the clock. */
    data class Redone(val act: Act, val at: Long, val again: Boolean) : Step
}

/**
 * A game's ordered records. Nothing leaves it: undone acts stay in [records] and are missing from [liveActs].
 * The first act, which creates the game, cannot be undone. An undo or redo with nothing to act on does nothing.
 */
class GameLog(val records: List<Record> = emptyList()) {
    /** The acts that count, with undo and redo applied. One redone after an act of the clock has the time of the redo. */
    val liveActs: List<Act>

    /** What undo would withdraw. */
    val undoable: Act?

    /** What redo would restore; gone with the next act that is not just about the clocks. */
    val redoable: Act?

    /** Time that stays uncounted although the acts that say so are withdrawn: a break happened, whatever is undone. */
    val breaks: List<Break>

    /** The records as what each did to [liveActs], those that did nothing left out. */
    internal val history: List<Step>

    init {
        val live = mutableListOf<Act>()
        val withdrawn = mutableListOf<Act>()
        // How many of the withdrawn, from the bottom, are older than an act of the clock done since.
        var overtaken = 0
        val kept = mutableMapOf<Act, List<Break>>()
        val steps = mutableListOf<Step>()
        records.forEach { record ->
            when (record) {
                is Act -> {
                    live += record
                    if (!record.isClockOnly) withdrawn.clear()
                    overtaken = withdrawn.size
                    steps += Step.Done(record)
                }

                is Undo -> {
                    val before = live.toList()
                    val count = minOf(record.acts, live.size - 1).coerceAtLeast(0)
                    steps += Step.Undone(record.at, count)
                    repeat(count) {
                        val act = live.removeAt(live.lastIndex)
                        // A view: a copy for each of the withdrawn would make a long rewind quadratic.
                        val later = before.subList(live.size + 1, before.size)
                        val pause = act.pause(after = later, now = record.at)
                        // Undoing just "Left out" means to count that time; a rewind past it does not.
                        kept[act] = listOfNotNull(pause) + if (withdrawn.isEmpty()) emptyList() else act.leftOut()
                        withdrawn += act
                    }
                }

                is Redo -> if (withdrawn.isNotEmpty()) {
                    val act = withdrawn.removeAt(withdrawn.lastIndex)
                    val again = withdrawn.size < overtaken
                    if (again) {
                        overtaken = withdrawn.size
                        // The clocks have run past this act, so it is done again now: no time may count twice.
                        kept[act] = kept[act].orEmpty() + act.leftOut()
                        live += act.copy(at = record.at)
                    } else {
                        kept -= act
                        live += act
                    }
                    steps += Step.Redone(live.last(), record.at, again)
                }
            }
        }
        liveActs = live
        undoable = live.drop(1).lastOrNull()
        redoable = withdrawn.lastOrNull()
        breaks = kept.values.flatten().sortedBy { it.from }
        history = steps
    }

    val canUndo: Boolean get() = undoable != null
    val canRedo: Boolean get() = redoable != null

    operator fun plus(record: Record): GameLog = GameLog(records + record)

    override fun equals(other: Any?): Boolean = other is GameLog && other.records == records

    override fun hashCode(): Int = records.hashCode()

    override fun toString(): String = "GameLog($records)"
}
