package orrery.app

import java.util.logging.Level
import java.util.logging.Logger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okio.IOException
import orrery.catalog.Catalog
import orrery.catalog.Ruleset
import orrery.game.GameId
import orrery.game.event.GameEvent
import orrery.game.log.Act
import orrery.game.log.Command
import orrery.game.log.GameLog
import orrery.game.log.GameState
import orrery.game.log.Record
import orrery.game.log.Redo
import orrery.game.log.Undo
import orrery.game.log.fold
import orrery.game.log.plus
import orrery.game.log.summary
import orrery.store.Clock
import orrery.store.GameFiles
import orrery.store.UncertainAppendException

/** Not Android's log, which plain unit tests do not have; on the device it ends up there. */
internal val logger: Logger = Logger.getLogger("Orrery")

/**
 * The open game.
 *
 * @property undo what undo would take back, in words; null when there is nothing
 * @property redo what redo would bring back, in words; null when there is nothing
 * @property readOnly nothing may be added to the file: this app cannot read all of it, or does not know how it ends
 * @property problem what the players must know about the file
 */
data class SessionState(
    val id: GameId,
    val log: GameLog,
    val game: GameState,
    val catalog: Catalog,
    val undo: String?,
    val redo: String?,
    val readOnly: Boolean = false,
    val problem: String? = null,
) {
    val ruleset: Ruleset get() = game.setup.ruleset
}

/**
 * Plays the open game and keeps its file. Everything here blocks for as long as it takes to put one line on the
 * disk, on purpose: a tap is either saved or not shown. Call it from the main thread.
 */
class GameSession(private val files: GameFiles, private val clock: Clock, private val catalog: Catalog) {
    private val _state = MutableStateFlow<SessionState?>(null)

    /** Null while no game is open. */
    val state: StateFlow<SessionState?> = _state.asStateFlow()

    /** Starts the game [id] with [events] as its first act and opens it. Throws when it cannot be saved. */
    fun create(id: GameId, events: List<GameEvent>) {
        val first = Act(clock.now(), events)
        files.create(id, first)
        _state.value = stateOf(id, GameLog(listOf(first)))
    }

    /** False, and logged, when there is no such game, not one act of it can be read, or showing it fails. */
    fun open(id: GameId): Boolean = try {
        load(id)
    } catch (e: Exception) { // Whatever a file or a fault in this app throws, the players must get back to Home.
        logger.log(Level.SEVERE, "The game ${id.value} cannot be opened", e)
        false
    }

    private fun load(id: GameId): Boolean {
        val saved = files.load(id)
        if (saved.log.liveActs.isEmpty()) return false
        _state.value = stateOf(id, saved.log).copy(
            readOnly = saved.readOnly,
            problem = when {
                saved.readOnly ->
                    "Line ${saved.unreadableLine} of this game cannot be read, perhaps because a newer Orrery wrote " +
                        "it. The game is shown up to there and cannot be changed."

                saved.torn -> "The last tap was not saved completely and is missing."

                else -> null
            },
        )
        return true
    }

    fun close() {
        _state.value = null
    }

    /** One tap, asked of the state as it is now. A command that found nothing to do leaves no act. */
    fun perform(command: Command) {
        val events = _state.value?.game?.command() ?: return
        if (events.isNotEmpty()) record(Act(clock.now(), events))
    }

    /** Withdraws the latest [steps] acts, or as many as there are, in one record: a rewind is never saved in part. */
    fun undo(steps: Int = 1) {
        val log = _state.value?.log ?: return
        val acts = minOf(steps, log.liveActs.size - 1)
        if (acts > 0) record(Undo(clock.now(), acts))
    }

    fun redo() {
        if (_state.value?.log?.canRedo == true) record(Redo(clock.now()))
    }

    private fun record(record: Record) {
        val before = _state.value ?: return
        if (before.readOnly) return
        try {
            files.append(before.id, record)
        } catch (_: UncertainAppendException) {
            _state.value = before.copy(
                readOnly = true,
                problem = "The last tap may or may not have been saved, so the game cannot be changed now. Open it " +
                    "again to see what was saved.",
            )
            return
        } catch (e: IOException) {
            _state.value = before.copy(problem = "That was not saved: ${e.message ?: "the file cannot be written"}.")
            return
        }
        val log = before.log + record
        _state.value = if (record is Act) {
            val game = before.game + record
            before.copy(
                log = log,
                game = game,
                undo = summary(before.game, record),
                redo = log.redoable?.let { summary(game, it) },
                problem = null,
            )
        } else {
            stateOf(before.id, log)
        }
    }

    private fun stateOf(id: GameId, log: GameLog): SessionState {
        val game = fold(catalog, log)
        return SessionState(
            id = id,
            log = log,
            game = game,
            catalog = catalog,
            undo = log.undoable?.let { summary(fold(catalog, log.liveActs.dropLast(1)), it) },
            redo = log.redoable?.let { summary(game, it) },
        )
    }
}
