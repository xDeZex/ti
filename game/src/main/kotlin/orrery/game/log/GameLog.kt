package orrery.game.log

/**
 * A game's ordered records. Nothing leaves it: undone acts stay in [records] and are missing from [liveActs].
 * The first act, which creates the game, cannot be undone. An undo or redo with nothing to act on does nothing.
 */
class GameLog(val records: List<Record> = emptyList()) {
    /** The acts that count, with undo and redo applied. */
    val liveActs: List<Act>

    /** What undo would withdraw. */
    val undoable: Act?

    /** What redo would restore; gone with the next act. */
    val redoable: Act?

    init {
        val live = mutableListOf<Act>()
        val withdrawn = mutableListOf<Act>()
        records.forEach { record ->
            when (record) {
                is Act -> {
                    live += record
                    withdrawn.clear()
                }

                is Undo -> repeat(minOf(record.acts, live.size - 1)) { withdrawn += live.removeAt(live.lastIndex) }

                is Redo -> if (withdrawn.isNotEmpty()) live += withdrawn.removeAt(withdrawn.lastIndex)
            }
        }
        liveActs = live
        undoable = live.drop(1).lastOrNull()
        redoable = withdrawn.lastOrNull()
    }

    val canUndo: Boolean get() = undoable != null
    val canRedo: Boolean get() = redoable != null

    operator fun plus(record: Record): GameLog = GameLog(records + record)

    override fun equals(other: Any?): Boolean = other is GameLog && other.records == records

    override fun hashCode(): Int = records.hashCode()

    override fun toString(): String = "GameLog($records)"
}
