package orrery.app

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.logging.Level
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okio.IOException
import orrery.app.ui.combat.Course
import orrery.app.ui.combat.SharedCourse
import orrery.app.ui.combat.courseJson
import orrery.app.ui.combat.firstThatReads
import orrery.app.ui.combat.isWithinLimits
import orrery.app.ui.combat.shared
import orrery.app.ui.combat.tables
import orrery.catalog.Catalog
import orrery.game.GameId
import orrery.game.log.GameState
import orrery.store.BattleFile
import orrery.sync.BattleWord
import orrery.sync.Reign
import orrery.sync.SharedBattle
import orrery.sync.Stamp
import orrery.sync.battleFits
import orrery.sync.capped
import orrery.sync.readBattleWord
import orrery.sync.readSharedBattle

private const val FASTER = "Somebody else was faster, so your tap in the battle did not count."
private const val NOT_TAKEN = "Your tap in the battle did not count: the device that shares the game could not take it."
private const val TOO_LONG = "This battle has gone on for too long to be shared, so your tap did not count."
private const val TOO_LARGE =
    "These fleets are too large to share: at most 10 of a unit on a side, and 30 fighters or infantry."
private const val NOT_BROUGHT =
    "The battle begun here cannot be shared, so no other device sees it. It is there again " +
        "when the game is this device's alone."
private const val STAYS_HERE =
    "The battle stays on this device: the one that shares the game needs a newer Orrery to share battles."
private const val CUT_OFF = "The battle goes on here once this device is connected again."

/** How this device takes part in the battle of the open game. */
internal sealed interface BattleTable {
    /**
     * What is done here or comes from others counts in the order in which it gets here. [side] is null without others.
     *
     * @property isAlone the game is this device's alone, or shared by one that does not share battles
     * @property isBehind that one is connected
     */
    class Orders(val reign: Reign, val side: HostSide?, val isAlone: Boolean = false, val isBehind: Boolean = false) :
        BattleTable

    /** Another device orders. */
    class Asks(val side: GuestSide) : BattleTable

    /** So it is, but that one cannot be reached. */
    data object Waits : BattleTable
}

/**
 * The battle of a game that is shared, or was (docs/SYNC.md, "Battles"). Lives on the main thread.
 *
 * Every device keeps the last state it heard of, so that any of them can go on with it. What is done on a joined device
 * shows there at once and counts when the host says it back; what does not count goes again.
 *
 * @param openGame the open game, whose galactic events and laws are part of its battle
 * @param file where the battle of a game is kept
 * @param id another one each time
 * @param tell says to the players of this device why something did not count
 * @param withdraw takes that back, once a later tap has counted
 */
@Stable
internal class SharedBattles(
    private val catalog: Catalog,
    private val openGame: () -> GameState?,
    private val file: (GameId) -> BattleFile,
    private val id: () -> String,
    private val tell: (String) -> Unit,
    private val withdraw: (String) -> Unit,
) {
    /**
     * What the screens show of a battle.
     *
     * @property id of the state it stands in
     * @property course null when there is none, or none that this app can show
     * @property unreadable there is one, of an app that is newer or older
     * @property here whether somebody at this device led to it
     * @property kept whether it is only what this device had in its file when the game was opened
     */
    class Shown(
        val game: GameId,
        val id: String,
        val course: Course?,
        val unreadable: Boolean,
        val here: Boolean,
        val kept: Boolean = false,
    )

    /** In the file. [fast] is this device's own way to look at it. */
    @Serializable
    private class Saved(val state: SharedBattle, val fast: Boolean = false)

    /** Something done here that the host has not said back yet. */
    private class Pending(val battle: SharedBattle, val course: Course?)

    private var game: GameId? = null
    private var state = SharedBattle.None
    private var pending = emptyList<Pending>()

    /** What is still to do once the host says that the battle, put away here, is. */
    private var leaving: (() -> Unit)? = null

    /** Whether this device has said over this connection what only it knew of. */
    private var brought = false

    /** Whether the host has said over this connection where the battle stands. Before that a tap could mean another one. */
    private var knows by mutableStateOf(false)

    /** So that the screens look at the [table] again, which they cannot watch. */
    private var changes by mutableIntStateOf(0)

    private var shown by mutableStateOf<Shown?>(null)
    private val _now = MutableStateFlow<Shown?>(null)

    /** The same for who has to follow it outside the screens. */
    val now: StateFlow<Shown?> = _now.asStateFlow()

    /** What this device is to the battle of the open game, looked at anew each time. */
    var table: () -> BattleTable = { BattleTable.Waits }

    /** A battle that this device had to itself has gone to the game, and is going on there. */
    var onSettled: (GameId, Course) -> Unit = { _, _ -> }

    /** As [Combatants.onFought], on the device that orders the battle. */
    var onFought: (GameId, Boolean) -> Unit = { _, _ -> }

    /** The battle of [game], and that there is none; null where it is this device's alone, as in a game never shared. */
    fun of(game: GameId?): Shown? =
        shown?.takeIf { it.game == game && (it.course != null || it.unreadable || isShared) }

    private val isShared: Boolean get() {
        changes
        return table().let { it !is BattleTable.Orders || it.side != null || (!it.isAlone && state.stamp.id != "") }
    }

    /** Whether what somebody does here now can count. */
    val takesActs: Boolean get() {
        changes
        return when (table()) {
            is BattleTable.Orders -> true
            is BattleTable.Asks -> knows
            BattleTable.Waits -> false
        }
    }

    /** Why the battle of [game] is not on all devices as it could be, or does not go on; null where all is well. */
    fun note(game: GameId?): String? {
        changes
        if (this.game != game) return null
        return when (val table = table()) {
            is BattleTable.Orders -> STAYS_HERE.takeIf { table.isBehind }
            is BattleTable.Asks -> null
            BattleTable.Waits -> CUT_OFF
        }
    }

    /** [game] is open: what this device last knew of its battle is there again. */
    fun open(game: GameId) {
        if (this.game == game) return
        this.game = game
        pending = emptyList()
        leaving = null
        state = SharedBattle.None
        val saved = try {
            file(game).read()?.let { json.decodeFromString<Saved>(it) }
        } catch (e: IllegalArgumentException) {
            logger.log(Level.WARNING, "The shared battle cannot be read", e)
            null
        }
        saved?.let { state = it.state.capped() }
        val read = read(state, before = null)
        show(
            state.stamp.id,
            read.course?.copy(fast = saved?.fast == true),
            read !is Read.Good,
            here = false,
            kept = true,
        )
    }

    /** What this device knew of the battle of the open game no longer counts: the game itself is another one now. */
    fun forget() {
        val game = game ?: return
        state = SharedBattle.None
        pending = emptyList()
        leaving = null
        remove(game)
        show(id = "", course = null, unreadable = false, here = false)
    }

    /** [game] is deleted: nothing of its battle stays in memory. For its file there is [remove]. */
    fun close(game: GameId) {
        if (this.game != game) return
        this.game = null
        state = SharedBattle.None
        pending = emptyList()
        leaving = null
        shown = null
        _now.value = null
    }

    /** The file of the battle of [game] goes. */
    fun remove(game: GameId) {
        keep { file(game).clear() }
    }

    /**
     * The [own] battle of this device goes to the game, or that there is none. It comes right after what this device
     * knows of, and claims no more: a battle that others had under a later host wins over it, whoever says so first.
     */
    fun bring(own: Course?) {
        val (battle, led) = worded(own, after = "") ?: run {
            tell(NOT_BROUGHT)
            // That there is none is known then, so it is not tried at every start.
            checkNotNull(worded(null, after = ""))
        }
        state = battle.copy(stamp = state.stamp.copy(turn = state.stamp.turn + 1, id = battle.stamp.id))
        show(battle.stamp.id, led, unreadable = false, here = true)
        save()
    }

    /** So many taps here are on their way to the host; once the connection has ended nobody here knows of them. */
    val undecided: Int get() = pending.size

    /** The [table] may be another one. */
    fun look() {
        changes++
    }

    /** The devices are connected anew, or no longer. What was under way to the host counts only if it says so again. */
    fun connected() {
        brought = false
        knows = false
        if (pending.isNotEmpty()) {
            pending = emptyList()
            showState(shown?.course)
        }
        (table() as? BattleTable.Orders)?.side?.battle(state.encode())
    }

    /**
     * Somebody at this device led from [seen] to [course]; to null when the battle is done with. It does not count when
     * what they saw is no longer what holds, and they hear so: then this is false.
     */
    fun play(course: Course?, seen: Course?): Boolean {
        val before = shown ?: return false
        val last = before.course
        if (course != null && last != null && course.isAs(last)) {
            show(before.id, course, unreadable = false, before.here)
            save()
            return true
        }
        if (seen != last) {
            // Behind a tap of their own, or for what others have done already, there is nothing to say.
            if (!before.here && course != last) tell(FASTER)
            return false
        }
        // Where the connection is gone the game says so itself.
        if (!takesActs) return refused(NOT_TAKEN)
        val (battle, led) = worded(course, before.id)
            ?: return refused(if (course?.now?.matchup?.isWithinLimits() == false) TOO_LARGE else TOO_LONG)
        when (val table = table()) {
            is BattleTable.Orders -> {
                if (order(battle.after(state, table), led, table, here = true)) settled(before.game, last)
                withdraw(FASTER)
            }

            is BattleTable.Asks -> {
                pending = pending + Pending(battle, led)
                show(battle.stamp.id, led, unreadable = false, here = true)
                table.side.battle(BattleWord(battle, before.id).encode())
            }

            BattleTable.Waits -> Unit
        }
        return true
    }

    /**
     * [play] to put away the battle that was [seen]. [counted] runs once it is put away for all: at once where this
     * device orders, else when the host says that there is no battle, and never when the host has another answer.
     */
    fun putAway(seen: Course?, counted: () -> Unit): Boolean {
        if (!play(null, seen)) return false
        if (table() is BattleTable.Asks) leaving = counted else counted()
        return true
    }

    private fun refused(why: String): Boolean {
        tell(why)
        return false
    }

    /**
     * What [course] is as a state that has no place yet, behind [after], and what is left of it there: without the fights
     * before the last one where all of them are too much. Null where others could not take that either.
     */
    private fun worded(course: Course?, after: String): Pair<SharedBattle, Course?>? =
        sequenceOf(course, course?.lastFight()).firstNotNullOfOrNull { led ->
            val shared = led?.shared()
            val text = shared?.takeIf { it.isWithinLimits(catalog) }?.let(courseJson::encodeToString)
            SharedBattle(Stamp(Reign(0, ""), 0, id()), BATTLE_VERSION, text)
                .takeIf { (text != null || course == null) && battleFits(BattleWord(it, after).encode()) }
                ?.let { it to led }
        }

    private fun settled(game: GameId, course: Course?) {
        if (course != null) onSettled(game, course)
    }

    private fun SharedBattle.after(last: SharedBattle, table: BattleTable.Orders) =
        copy(stamp = Stamp(table.reign, last.stamp.turn + 1, stamp.id))

    private fun order(battle: SharedBattle, course: Course?, table: BattleTable.Orders, here: Boolean): Boolean {
        val was = shown?.course.isFought
        val unreadable = battle.battle != null && course == null
        state = battle
        show(battle.stamp.id, course, unreadable, here)
        val saved = save()
        table.side?.battle(battle.encode())
        // Of one that cannot be read nobody here can say whether it goes on.
        val game = game
        if (game != null && !unreadable && was != course.isFought) onFought(game, course.isFought)
        return saved
    }

    /**
     * The joined device [from] said this. What it did on a state that has passed counts for nothing, and needs no answer:
     * what came instead is on its way to it.
     */
    fun told(from: Int, said: String) {
        val table = table() as? BattleTable.Orders ?: return
        val word = readBattleWord(said)
        val next = when {
            word == null -> null
            word.after == null -> word.battle.takeIf { it.stamp > state.stamp && it.stamp.reign <= table.reign }
            word.after != state.stamp.id -> return
            else -> word.battle.after(state, table)
        }
        val read = next?.let { read(it, shown?.course) }
        if (next == null || read is Read.Broken || !battleFits(BattleWord(next, next.stamp.id).encode())) {
            table.side?.battleFor(from)
        } else {
            val before = shown
            val saved = order(next, read?.course, table, here = false)
            if (saved && word?.after != null && before != null) settled(before.game, before.course)
        }
    }

    /** The host said this. */
    fun heard(said: String) {
        val table = table() as? BattleTable.Asks ?: return
        val battle =
            said.takeIf(::battleFits)?.let(::readSharedBattle)
                ?: return logger.log(Level.WARNING, "What the host says of the battle is none")
        if (!brought && !knows && state.stamp > battle.stamp) {
            brought = true
            // The host missed what this device still heard of. It says so, or that it cannot take it.
            table.side.battle(BattleWord(state).encode())
            return
        }
        val isFirst = !knows
        knows = true
        val mine = pending.indexOfFirst { it.battle.stamp.id == battle.stamp.id }
        val repeated = battle.stamp == state.stamp
        state = battle
        if (battle.battle == null) leaving?.invoke()
        // Else the answer is another one, unless it is to a tap before that one.
        if (battle.battle == null || mine < 0 || mine == pending.lastIndex) leaving = null
        // It has come to the host, if this device brought it.
        if (repeated && battle.battle != null && save()) shown?.let { settled(it.game, it.course) }
        when {
            // What is shown went on from there already, or stands there.
            mine >= 0 -> {
                pending = pending.drop(mine + 1)
                withdraw(FASTER)
            }

            // Whoever follows [now] hears that it still holds.
            repeated && pending.isEmpty() -> {
                val now = shown
                if (isFirst && now != null) show(now.id, now.course, now.unreadable, now.here)
                return
            }

            else -> {
                val meant = pending.lastOrNull()
                val before = shown?.course
                pending = emptyList()
                // Two who tapped the same have both got what they wanted, and both did it.
                showState(before) { meant?.leadsTo(it) == true }
                if (meant != null) {
                    if (meant.leadsTo(shown?.course)) {
                        withdraw(FASTER)
                    } else {
                        tell(if (repeated) NOT_TAKEN else FASTER)
                    }
                }
            }
        }
        save()
    }

    private fun Pending.leadsTo(there: Course?): Boolean =
        if (course == null || there == null) course == there else course.isAs(there)

    private fun showState(before: Course?, isMine: (Course?) -> Boolean = { false }) {
        val read = read(state, before)
        show(state.stamp.id, read.course, read !is Read.Good, here = isMine(read.course))
    }

    private fun show(id: String, course: Course?, unreadable: Boolean, here: Boolean, kept: Boolean = false) {
        val now = game?.let { Shown(it, id, course, unreadable, here, kept) }
        shown = now
        _now.value = now
    }

    private sealed class Read(val course: Course?) {
        class Good(course: Course?) : Read(course)

        /** Of an app with other battles. */
        data object Foreign : Read(null)

        /** It says that it is one of this app's, and is none. */
        data object Broken : Read(null)
    }

    private fun read(battle: SharedBattle, before: Course?): Read {
        val text = battle.battle ?: return Read.Good(null)
        if (battle.version != BATTLE_VERSION) return Read.Foreign
        return try {
            val shared = courseJson.decodeFromString<SharedCourse>(text)
            Read.Good(catalog.tables(openGame()).firstThatReads { shared.course(it, before) })
        } catch (e: RuntimeException) { // Whatever a battle that cannot be brings about when it is played.
            logger.log(Level.WARNING, "The shared battle cannot be shown", e)
            Read.Broken
        }
    }

    private fun save(): Boolean {
        val game = game ?: return false
        return keep { file(game).write(json.encodeToString(Saved(state, shown?.course?.fast == true))) }
    }

    /** As for a battle of this device alone: one that cannot be saved is still played. False when it was not. */
    private fun keep(change: () -> Unit): Boolean = try {
        change()
        true
    } catch (e: IOException) {
        logger.log(Level.WARNING, "The shared battle was not saved", e)
        false
    }

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
    }
}
