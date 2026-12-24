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
import orrery.game.setup.keepsBounds
import orrery.store.Clock
import orrery.store.GameFiles
import orrery.store.UncertainAppendException
import orrery.store.readRecord
import orrery.sync.BringBack
import orrery.sync.Do
import orrery.sync.TakeBack
import orrery.sync.Unreadable
import orrery.sync.Wish

private const val MOVED_ON = "The game had just moved on, so nothing was undone or redone. Look at the button again."

/** Milliseconds by which another device's acts may be ahead of this one's time, in case its clock was set meanwhile. */
private const val AHEAD = 60 * 60_000L

/** Not Android's log, which plain unit tests do not have; on the device it ends up there. */
internal val logger: Logger = Logger.getLogger("Orrery")

/**
 * The open game.
 *
 * @property undo what undo would take back, in words; null when there is nothing
 * @property redo what redo would bring back, in words; null when there is nothing
 * @property readOnly nothing may be added to the file: this app cannot read all of it, or does not know how it ends
 * @property problem what the players must know about the file
 * @property here the last record was asked for on this device, since the game was opened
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
    val here: Boolean = false,
) {
    val ruleset: Ruleset get() = game.setup.ruleset
}

/** What became of lines that another device had beyond the open game. */
internal enum class Taken { Saved, Unreadable, NotSaved }

/** What stands between the open game and its file while other devices share it. Called on the main thread. */
interface Shared {
    /** This device follows another, which saves the taps: they go to [perform], [undo] and [redo] and not to the file. */
    val elsewhere: Boolean

    fun perform(command: Command)

    fun undo(acts: Int)

    fun redo()

    /** [line] is in the file, and shown. */
    fun saved(line: String)

    /** The session shows another game or none now, or no longer knows what the file holds. */
    fun left()
}

/**
 * Plays the open game and keeps its file. Everything here blocks for as long as it takes to put one line on the
 * disk, on purpose: a tap is either saved or not shown. Call it from the main thread.
 */
class GameSession(private val files: GameFiles, private val clock: Clock, private val catalog: Catalog) {
    private val _state = MutableStateFlow<SessionState?>(null)

    /** Null while no game is open. */
    val state: StateFlow<SessionState?> = _state.asStateFlow()

    /** Null while the open game is this device's alone. */
    internal var shared: Shared? = null

    /** Whether the open game is one that this device hosts, also while nobody can connect yet. */
    internal var hosts: () -> Boolean = { false }

    /** What stays true whatever is done in the open game, until it is withdrawn: every act shows it again. */
    private var lasting: String? = null

    private fun leaveShared() = shared?.let {
        shared = null
        it.left()
    }

    /** Starts the game [id] with [events] as its first act, made [at], and opens it. Throws when it cannot be saved. */
    fun create(id: GameId, events: List<GameEvent>, at: Long = clock.now()) {
        val first = Act(at, events)
        files.create(id, first)
        leaveShared()
        lasting = null
        _state.value = stateOf(id, GameLog(listOf(first)))
    }

    /**
     * False, and logged, when there is no such game, not one act of it can be read, or showing it fails.
     *
     * @param shared what stands between the game and its file from the first moment on
     * @param held why the game takes no acts for now, in words; null when it does
     */
    internal fun open(id: GameId, shared: Shared? = null, held: String? = null): Boolean = try {
        load(id, shared, held)
    } catch (e: Exception) { // Whatever a file or a fault in this app throws, the players must get back to Home.
        logger.log(Level.SEVERE, "The game ${id.value} cannot be opened", e)
        false
    }

    private fun load(id: GameId, shared: Shared?, held: String?): Boolean {
        val saved = files.load(id)
        if (saved.log.liveActs.isEmpty()) return false
        val opened = stateOf(id, saved.log)
        leaveShared()
        this.shared = shared
        lasting = null
        _state.value = opened.copy(
            readOnly = saved.readOnly || held != null,
            problem = when {
                saved.readOnly -> unreadable(saved.unreadableLine)
                held != null -> held
                saved.torn -> "The last tap was not saved completely and is missing."
                else -> null
            },
        )
        return true
    }

    private fun unreadable(line: Int?) =
        "Line $line of this game cannot be read, perhaps because a newer Orrery wrote it. The game is shown up to " +
            "there and cannot be changed."

    fun close() {
        leaveShared()
        lasting = null
        _state.value = null
    }

    /** One tap, asked of the state as it is now. A command that found nothing to do leaves no act. */
    fun perform(command: Command) {
        following()?.let { return it.perform(command) }
        val events = _state.value?.game?.command() ?: return
        if (events.isNotEmpty()) record(Act(stamp(), events), here = true)
    }

    /**
     * Withdraws the latest [steps] acts, or as many as there are, in one record: a rewind is never saved in part. Does
     * nothing but say so when the game no longer has the [seen] records it had when the button said what it would undo.
     */
    fun undo(steps: Int = 1, seen: Int? = null) {
        val log = _state.value?.log ?: return
        val acts = minOf(steps, log.liveActs.size - 1)
        if (acts <= 0 || movedOn(seen)) return
        following()?.let { return it.undo(acts) }
        record(Undo(stamp(), acts), here = true)
    }

    /** [seen] as in [undo]. */
    fun redo(seen: Int? = null) {
        if (_state.value?.log?.canRedo != true || movedOn(seen)) return
        following()?.let { return it.redo() }
        record(Redo(stamp()), here = true)
    }

    private fun movedOn(seen: Int?): Boolean {
        val now = _state.value
        val moved = seen != null && now?.log?.records?.size != seen
        if (moved) tell(MOVED_ON)
        return moved
    }

    /** Null also while the game takes no acts, which is found out where they are saved. */
    private fun following(): Shared? = shared?.takeIf { it.elsewhere && _state.value?.readOnly == false }

    /** While others watch, or may have the game from this host, no act is older than the one before it, whatever was done to this device's clock. */
    private fun stamp(): Long {
        val last = if (shared == null && !hosts()) null else _state.value?.log?.records?.lastOrNull()?.at
        return maxOf(clock.now(), last ?: Long.MIN_VALUE)
    }

    /** Does what another device asks for. False when it is not saved. */
    internal fun take(wish: Wish): Boolean {
        val now = _state.value?.takeUnless { it.readOnly } ?: return false
        val record = when (wish) {
            is Do -> wish.events.takeIf { it.isNotEmpty() && it.all(GameEvent::keepsBounds) }?.let { Act(stamp(), it) }
            is TakeBack -> if (wish.acts in 1 until now.log.liveActs.size) Undo(stamp(), wish.acts) else null
            BringBack -> if (now.log.canRedo) Redo(stamp()) else null
            Unreadable -> null
        } ?: return false
        try {
            now.after(record)
        } catch (e: Exception) { // From a stranger's app: what cannot be shown must not get into the file.
            logger.log(Level.WARNING, "A wish cannot be shown", e)
            return false
        }
        return record(record, here = false)
    }

    /**
     * Puts [lines] of the host into the file as they are, and then shows what they say, up to one this app cannot read.
     * [asked] is what this device waits for the host to do.
     *
     * @throws okio.IOException when they cannot be saved; nothing of them is shown then
     */
    internal fun receive(lines: List<String>, asked: Wish? = null) {
        val before = _state.value ?: return
        files.append(before.id, lines)
        val here = lines.singleOrNull()?.let(::readRecord)?.let { asked?.ledTo(it) } == true
        _state.value = before.copy(here = here).after(lines)
    }

    /**
     * Puts [lines] into the file as they are, which another device had beyond this one, and shows what they say. All or
     * none: what this app cannot read or show must not get into a game that it hosts.
     */
    internal fun take(lines: List<String>): Taken {
        val before = _state.value?.takeUnless { it.readOnly } ?: return Taken.NotSaved
        val after = try {
            before.copy(here = false).after(lines)
        } catch (e: Exception) { // From another's app, as in the other take.
            logger.log(Level.WARNING, "What another device has cannot be shown", e)
            return Taken.Unreadable
        }
        val added = after.log.records.drop(before.log.records.size - 1)
        if (after.readOnly || !added.isPlausible()) return Taken.Unreadable
        save(before, "What another device has of this game") { files.append(before.id, lines) } ?: return Taken.NotSaved
        _state.value = after
        return Taken.Saved
    }

    /** Whether what follows the first is what a device can have written that keeps to what [take] asks of a wish. */
    private fun List<Record>.isPlausible() = zipWithNext().all { (before, record) ->
        val sound = record !is Act || (record.events.isNotEmpty() && record.events.all(GameEvent::keepsBounds))
        // A time ahead of this device's would hold up every act after it: none is older than the one before.
        sound && record.at in before.at..maxOf(before.at, clock.now() + AHEAD)
    }

    /** As [after] one record for each line, but the log is built once however many there are. */
    private fun SessionState.after(lines: List<String>): SessionState {
        if (readOnly) return this
        // The header and the records before it are above an unreadable one.
        val records = lines.asSequence().map(::readRecord).takeWhile { it != null }.filterNotNull().toList()
        val read = when (records.size) {
            0 -> this
            1 -> after(records.single())
            else -> stateOf(id, GameLog(log.records + records)).copy(problem = lasting, here = here)
        }
        if (records.size == lines.size) return read
        return read.copy(readOnly = true, problem = unreadable(read.log.records.size + 2))
    }

    /** Shows [problem] and takes no more acts until the game is opened again. */
    internal fun freeze(problem: String) {
        _state.value = _state.value?.copy(readOnly = true, problem = problem)
    }

    /** Shows [problem] until the next act. A game that takes no acts already says why. */
    internal fun tell(problem: String) {
        val now = _state.value ?: return
        if (!now.readOnly) _state.value = now.copy(problem = problem)
    }

    /** Shows [problem] until it is withdrawn. Something else may be told meanwhile; the next act brings this back. */
    internal fun keepTelling(problem: String) {
        lasting = problem
        tell(problem)
    }

    /** Takes back [problem], if it is what still stands there. */
    internal fun withdraw(problem: String) {
        if (lasting == problem) lasting = null
        val now = _state.value ?: return
        if (!now.readOnly && now.problem == problem) _state.value = now.copy(problem = lasting)
    }

    /** False when it is not saved. */
    private fun record(record: Record, here: Boolean): Boolean {
        val before = _state.value ?: return false
        if (before.readOnly) return false
        val line = save(before, "That") { files.append(before.id, record) } ?: return false
        _state.value = before.copy(here = here).after(record)
        shared?.saved(line)
        return true
    }

    /** What [write] gives. When it fails the game stays as [before], says that [what] was not saved, and this is null. */
    private fun <T : Any> save(before: SessionState, what: String, write: () -> T): T? = try {
        write()
    } catch (_: UncertainAppendException) {
        _state.value = before.copy(
            readOnly = true,
            problem = "The last tap may or may not have been saved, so the game cannot be changed now. Open it " +
                "again to see what was saved.",
        )
        leaveShared()
        null
    } catch (e: IOException) {
        _state.value = before.copy(problem = "$what was not saved: ${e.message ?: "the file cannot be written"}.")
        null
    }

    private fun SessionState.after(record: Record): SessionState {
        val log = log + record
        if (record !is Act) return stateOf(id, log).copy(problem = lasting, here = here)
        val after = game + record
        return copy(
            log = log,
            game = after,
            undo = summary(game, record),
            redo = log.redoable?.let { summary(after, it) },
            problem = lasting,
        )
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

/** Whether [record] is what came of this. Somebody else's that is the same was meant the same. */
private fun Wish.ledTo(record: Record) = when (this) {
    is Do -> record is Act && record.events == events
    is TakeBack -> record is Undo && record.acts == acts
    BringBack -> record is Redo
    Unreadable -> false
}
