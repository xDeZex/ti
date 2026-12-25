package orrery.game.log

import orrery.game.clock.Break
import orrery.game.clock.isClockOnly
import orrery.game.clock.leftOut
import orrery.game.clock.pause
import orrery.game.event.ClockPaused
import orrery.game.event.ClockResumed
import orrery.game.event.GameEvent

// The app writes each twice for a battle, so that the act says who made it; for undo they are the same.
private val Act.pauses get() = events.isAll(ClockPaused)
private val Act.resumes get() = events.isAll(ClockResumed)

private fun List<GameEvent>.isAll(event: GameEvent) = isNotEmpty() && all { it == event }

/** What one record did to the live acts: added [Done.act], or withdrew or restored some. */
internal sealed interface Step {
    data class Done(val act: Act) : Step

    /** [counted] as in [Undo]. */
    data class Undone(val at: Long, val acts: Int, val counted: Boolean) : Step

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

    /** The act one undo is for: the last one, or the one before a pause that has ended, which goes along with it. */
    val undoable: Act?

    /** How many acts that undo withdraws. */
    val undoSteps: Int

    /**
     * The act one redo is for; gone with the next act that is not just about the clocks. Pauses that have ended go
     * along with the act before them, as one undo takes both, and are nothing to bring back on their own.
     */
    val redoable: Act?

    /** How many acts that redo restores. */
    private val redoSteps: Int

    /** Whether one undo gives back time that [undoable] left out, though pauses since are withdrawn before it. */
    private val undoCounts: Boolean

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
                    steps += Step.Undone(record.at, count, record.counted)
                    repeat(count) { undone ->
                        val act = live.removeAt(live.lastIndex)
                        // A view: a copy for each of the withdrawn would make a long rewind quadratic.
                        val later = before.subList(live.size + 1, before.size)
                        val pause = act.pause(after = later, now = record.at)
                        // Undoing just "Left out" means to count that time; a rewind past it does not.
                        val counts = withdrawn.isEmpty() || (record.counted && undone == count - 1)
                        kept[act] = listOfNotNull(pause) + if (counts) emptyList() else act.leftOut()
                        withdrawn += act
                    }
                }

                is Redo -> repeat(minOf(record.acts, withdrawn.size)) {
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
        val pauses = live.subList(minOf(1, live.size), live.size).asReversed().endedPauses(latestFirst = true)
        undoSteps = minOf(pauses + 1, live.size - 1).coerceAtLeast(0)
        undoable = if (undoSteps == 0) null else live[live.size - undoSteps]
        undoCounts = undoable?.leftOut().orEmpty().isNotEmpty() && (undoSteps > 1 || withdrawn.isNotEmpty()) &&
            withdrawn.all { it.pauses || it.resumes }
        // The latest withdrawn is the one done first.
        val toCome = withdrawn.asReversed()
        val before = toCome.endedPauses(latestFirst = false)
        redoable = toCome.getOrNull(before)
        redoSteps = if (redoable == null) {
            0
        } else {
            before + 1 + toCome.subList(before + 1, toCome.size).endedPauses(latestFirst = false)
        }
        breaks = kept.values.flatten().sortedBy { it.from }
        history = steps
    }

    /** How many acts from the start of these on only began and ended pauses, the [latestFirst] or last. */
    private fun List<Act>.endedPauses(latestFirst: Boolean): Int = 2 * asSequence().chunked(2).takeWhile { pair ->
        val (from, to) = if (latestFirst) pair.last() to pair.first() else pair.first() to pair.last()
        from.pauses && to.resumes
    }.count()

    val canUndo: Boolean get() = undoable != null
    val canRedo: Boolean get() = redoable != null

    /** The record that withdraws the latest [acts] at the time [at]: by default what one undo is for. */
    fun undo(at: Long, acts: Int = undoSteps): Undo = Undo(at, acts, counted = undoCounts && acts == undoSteps)

    /** The record that restores what one redo is for. */
    fun redo(at: Long): Redo = Redo(at, redoSteps)

    operator fun plus(record: Record): GameLog = GameLog(records + record)

    override fun equals(other: Any?): Boolean = other is GameLog && other.records == records

    override fun hashCode(): Int = records.hashCode()

    override fun toString(): String = "GameLog($records)"
}
