package orrery.app

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okio.IOException
import orrery.catalog.Catalog
import orrery.catalog.Ruleset
import orrery.game.GameId
import orrery.game.event.GameEvent
import orrery.game.log.Act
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

/**
 * The open game.
 *
 * @property undo what undo would take back, in words; null when there is nothing
 * @property redo what redo would bring back, in words; null when there is nothing
 * @property readOnly this app cannot read the whole file, so nothing may be added to it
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

    /** False when there is no such game. */
    fun open(id: GameId): Boolean {
        val saved = try {
            files.load(id)
        } catch (_: IOException) {
            return false
        }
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

    /** One tap. A command that found nothing to do gives no events and leaves no act. */
    fun perform(events: List<GameEvent>) {
        if (events.isNotEmpty()) record(Act(clock.now(), events))
    }

    fun undo() {
        if (_state.value?.log?.canUndo == true) record(Undo(clock.now()))
    }

    fun redo() {
        if (_state.value?.log?.canRedo == true) record(Redo(clock.now()))
    }

    private fun record(record: Record) {
        val before = _state.value ?: return
        if (before.readOnly) return
        try {
            files.append(before.id, record)
        } catch (e: IOException) {
            _state.value = before.copy(problem = "That was not saved: ${e.message ?: "the file cannot be written"}.")
            return
        }
        val log = before.log + record
        _state.value = if (record is Act) {
            before.copy(
                log = log,
                game = before.game + record,
                undo = summary(before.game, record),
                redo = null,
                problem = null,
            )
        } else {
            stateOf(before.id, log)
        }
    }

    private fun stateOf(id: GameId, log: GameLog): SessionState {
        val game = fold(catalog, log.liveActs)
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
