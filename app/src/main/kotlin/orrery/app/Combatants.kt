package orrery.app

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.logging.Level
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.decodeFromJsonElement
import okio.IOException
import orrery.app.ui.combat.Course
import orrery.app.ui.combat.Given
import orrery.app.ui.combat.Placement
import orrery.app.ui.combat.SavedCourse
import orrery.app.ui.combat.courseJson
import orrery.app.ui.combat.following
import orrery.app.ui.combat.givenTo
import orrery.app.ui.combat.shared
import orrery.combat.Battlefield
import orrery.combat.Invasion
import orrery.combat.Matchup
import orrery.combat.Side
import orrery.game.GameId
import orrery.game.log.GameState
import orrery.store.BattleFile

/**
 * Of the battle in its file. It goes up with every release whose battles do not go on from those of the last one, also
 * where the old text can still be read: what is missing in it would pass for nothing. A file of another version is no
 * battle. The first one, of 0.162, had no number.
 */
internal const val BATTLE_VERSION = 5

/** Begun and not ended: while this holds the turn clock stands. */
internal val Course?.isFought: Boolean get() = this != null && now.ending == null

/**
 * What is on the combat screens: the two sides, and their battle. Each game has its own sides, and so have the odds
 * opened from home, whose game is null. There is one battle at a time, and only the game it began in shows it.
 *
 * The battle is in its [file] before it is on the screen, with the sides the odds show for it, and the sides of every
 * game are in [sides]. The battle of each game that another took the place of, or that Done put away, is in [putAside]
 * until it is brought back, and there before the battle's own file lets go of it. Building this reads all three.
 *
 * @param shared has the battle of a shared game instead, which is beside the one here
 */
@Stable
class Combatants internal constructor(
    private val file: BattleFile,
    private val sides: BattleFile,
    private val putAside: BattleFile,
    internal val shared: SharedBattles? = null,
) {
    private val matchups = mutableStateMapOf<GameId?, Matchup>()
    private var battle by mutableStateOf<Battle?>(null)

    /** By game, what the sides entered there have from the game, by seat. */
    private val given = mutableMapOf<GameId?, Map<Int, Given>>()

    /** Of a battle that was in the file and that this version cannot read, until another one is saved. */
    private var lost by mutableStateOf<Head?>(null)

    val placement = Placement()

    /**
     * By game, what [bringBack] can have back: the last of them that is not on the table. There are two only while one
     * takes the place of the other and the battle's own file may not say so yet.
     */
    private val aside = mutableStateMapOf<GameId?, List<Course>>()

    /** By game, the invasion that goes on. Not saved: after a restart no next planet is offered. */
    private val invasions = mutableStateMapOf<GameId?, Invasion>()

    private class Battle(val game: GameId?, val course: Course)

    /** [version] has no default: a file without one is older than all that have it. */
    @Serializable
    private class Saved(val version: Int, val game: GameId? = null, val matchup: Matchup, val course: SavedCourse)

    /** One of [aside] in its file, with a [version] as [Saved] has it. */
    @Serializable
    private class Aside(val version: Int, val game: GameId? = null, val course: SavedCourse)

    /** What can be told of a battle that cannot be read. */
    @Serializable
    private class Head(val game: GameId? = null)

    @Serializable
    private class Sides(val game: GameId? = null, val matchup: Matchup, val given: Map<Int, Given> = emptyMap())

    /**
     * A battle of a game began or ended by what happened here, for the device that orders it: this one for its own, and
     * for a shared one the host.
     */
    var onFought: (GameId, fought: Boolean) -> Unit = { _, _ -> }

    init {
        shared?.onSettled = ::settled
        shared?.onFought = { game, fought -> onFought(game, fought) }
        val text = file.read()
        try {
            text?.let {
                val saved = courseJson.decodeFromString<Saved>(it)
                require(saved.version == BATTLE_VERSION) { "It has version ${saved.version}, not $BATTLE_VERSION" }
                battle = Battle(saved.game, saved.course.course())
                matchups[saved.game] = saved.matchup
            }
        } catch (e: RuntimeException) { // Whatever a file throws, or a battle of another version: then there is none.
            logger.log(Level.WARNING, "The battle cannot be read", e)
            lost = text?.let(::head)
        }
        // After the battle: the sides may have been changed since it was saved.
        try {
            sides.read()?.let { text ->
                courseJson.decodeFromString<List<Sides>>(text).forEach {
                    matchups[it.game] = it.matchup
                    given[it.game] = it.given
                }
            }
        } catch (e: RuntimeException) {
            logger.log(Level.WARNING, "The sides cannot be read", e)
        }
        try {
            putAside.read()?.let { courseJson.decodeFromString<List<JsonElement>>(it).forEach(::readAside) }
        } catch (e: RuntimeException) {
            logger.log(Level.WARNING, "The battles set aside cannot be read", e)
        }
    }

    /** One that cannot be read does not cost the others. */
    private fun readAside(element: JsonElement) {
        try {
            val saved = courseJson.decodeFromJsonElement<Aside>(element)
            require(saved.version == BATTLE_VERSION) { "It has version ${saved.version}, not $BATTLE_VERSION" }
            aside[saved.game] = aside[saved.game].orEmpty() + saved.course.course()
        } catch (e: RuntimeException) { // As for the battle itself.
            logger.log(Level.WARNING, "A battle set aside cannot be read", e)
        }
    }

    private fun head(text: String): Head? = try {
        courseJson.decodeFromString<Head>(text)
    } catch (e: IllegalArgumentException) { // SerializationException is one.
        logger.log(Level.WARNING, "Nothing can be told of that battle", e)
        null
    }

    /** Whether the battle that was saved for [game] is gone, because this version cannot read it. */
    fun isLost(game: GameId?): Boolean = lost.let { it != null && it.game == game } && battle(game) == null

    /** Somebody has read that. It goes with the file, so that it is said no more after a restart. */
    fun seenLost() {
        if (battle == null) keep(file) { clear() }
    }

    /** Whether a battle is being fought that is not over yet. */
    val isUnderWay: Boolean
        get() = listOfNotNull(battle?.course, shared?.now?.value?.course).any { it.now.step != null }

    /**
     * Where nobody has chosen the sides on this device, those of the battle that others began, or else [untouched].
     * With the [state] of the game, what was chosen follows it where the table has not set otherwise.
     */
    fun matchup(game: GameId?, untouched: Matchup = Matchup(), state: GameState? = null): Matchup {
        val chosen = matchups[game] ?: return shared?.of(game)?.course?.now?.matchup ?: untouched
        return state?.following(chosen, given[game].orEmpty()) ?: chosen
    }

    /** The sides as the table now has them. With the [state] of the game, what is as it says goes on following it. */
    fun choose(game: GameId?, matchup: Matchup, state: GameState? = null) {
        battle?.takeIf { it.game == game }?.let { save(it, matchup) }
        matchups[game] = matchup
        if (state != null) given[game] = state.givenTo(matchup)
        saveSides()
    }

    fun invasion(game: GameId?): Invasion? = invasions[game]

    /** Goes on to a [planet], after the battle before it has been put away. */
    fun invade(game: GameId?, planet: Invasion, state: GameState? = null) {
        choose(game, planet.sides, state)
        invasions[game] = planet
    }

    fun battle(game: GameId?): Course? {
        val shared = shared?.of(game)
        return if (shared == null) battle?.takeIf { it.game == game }?.course else shared.course
    }

    /** Whether others fight a battle in [game] that this app cannot show, being newer or older than theirs. */
    fun isUnreadable(game: GameId?): Boolean = shared?.of(game)?.unreadable == true

    /** Whether the battle of [game] can go on here now. It cannot while the device that orders it is out of reach. */
    fun takesActs(game: GameId?): Boolean = shared?.of(game) == null || shared.takesActs

    /** What to say beside the battle of [game] on how it is shared; null for nothing. */
    fun note(game: GameId?): String? = shared?.note(game)

    /** Whether there is a battle that [game] does not show, and that one begun there takes the place of. */
    fun isElsewhere(game: GameId?): Boolean = shared?.of(game) == null && battle.let { it != null && it.game != game }

    /**
     * The battle as it now stands, or another one in its place, by somebody who has [seen] this one. False when it does
     * not count.
     */
    fun play(game: GameId?, course: Course, seen: Course? = battle(game)): Boolean {
        if (shared?.of(game) != null) return shared.play(course, seen)
        val last = battle
        val next = Battle(game, course)
        save(next, matchups[game] ?: course.now.matchup)
        lost = null
        battle = next
        // The one of another game that had this one's place is gone.
        if (last != null && last.game != game) fought(last.game, was = last.course, now = null)
        fought(game, was = last?.takeIf { it.game == game }?.course, now = course)
        return true
    }

    /** [play] for a battle that takes the place of another, which its own game can have back. */
    fun begin(game: GameId?, course: Course, seen: Course? = battle(game)): Boolean {
        val replaced = if (shared?.of(game) != null) {
            seen?.let { Battle(game, it) }
        } else {
            battle
        }
        val before = replaced?.let { aside[it.game] }.orEmpty()
        // Both until the battle's own file is written: a kill in between loses neither.
        replaced?.let { keepAside(it.game, before + it.course) }
        val counts = play(game, course, seen)
        replaced?.let { keepAside(it.game, if (counts) listOf(it.course) else before) }
        if (counts && course.now.field == Battlefield.Space) invasions.remove(game)
        return counts
    }

    /** The battle that [game] can have back; null where there is none. */
    fun setAside(game: GameId?): Course? = aside[game]?.lastOrNull { battle(game)?.isAs(it) != true }

    /**
     * Has [setAside] again, which takes the place of the battle there is as any other does. Its sides come with it,
     * unless others have been entered that no battle holds. False when it does not count.
     */
    fun bringBack(game: GameId?): Boolean {
        val back = setAside(game) ?: return false
        val now = battle(game)
        val here = matchup(game)
        if (!begin(game, back, now)) return false
        // It is on the table now, and in the battle's own file.
        keepAside(game, aside[game].orEmpty().filterNot { it === back })
        val noUnits = Side.entries.all { side -> here.party(side).counts.values.all { it == 0 } }
        if (noUnits || here == now?.now?.matchup) choose(game, back.now.matchup)
        return true
    }

    /** Puts the battle away that was [seen] in [game]. On a joined device the sides stay until the host has done so. */
    fun done(game: GameId? = null, seen: Course? = battle(game)) {
        val before = aside[game].orEmpty()
        // Before the battle's own file lets go of it.
        seen?.let { keepAside(game, before + it) }
        if (shared?.of(game) != null) {
            if (!shared.putAway(seen) { seen?.let { clearSides(game, it) } }) return keepAside(game, before)
            seen?.let { keepAside(game, listOf(it)) }
            invasions.remove(game)
        } else {
            val last = battle?.takeIf { it.game == game }?.course
            putAway()
            fought(game, was = last, now = null)
            seen?.let { leave(game, it) }
        }
    }

    /** Done on [course], also where others have put it away already. It can be had back. */
    fun leave(game: GameId?, course: Course) {
        keepAside(game, listOf(course))
        invasions.remove(game)
        clearSides(game, course)
    }

    /**
     * Once [course] is over, the next fight of [game] starts from clean sides. Fleets entered since are not its own, and
     * stay. On a joined device this comes after Done, when an invasion may have begun: that is not touched.
     */
    private fun clearSides(game: GameId?, course: Course) {
        if (course.now.step != null || matchups[game] != course.now.matchup) return
        matchups.remove(game)
        given.remove(game)
        saveSides()
    }

    /**
     * The [game] is deleted, and with it its sides and its battle. What is left to do to the files is returned: it is
     * not for the main thread, on which this is called.
     */
    fun remove(game: GameId): () -> Unit {
        val fought = battle?.game == game || (lost?.game == game && battle == null)
        if (battle?.game == game) battle = null
        if (lost?.game == game) lost = null
        invasions.remove(game)
        val asideLeft = if (aside.remove(game) != null) encodedAside() else null
        shared?.close(game)
        given.remove(game)
        val left = if (matchups.remove(game) != null) encodedSides() else null
        return {
            shared?.remove(game)
            if (fought) keep(file) { clear() }
            left?.let { keep(sides) { write(it) } }
            asideLeft?.let { keep(putAside) { write(it) } }
        }
    }

    /** Whether somebody at this device led to what the screens of [game] show now. */
    fun isOwnAct(game: GameId?): Boolean = shared?.of(game)?.here != false

    /**
     * [game] is about to be shared, or to be so with its battle. What this device shows of its own goes to all; it is
     * kept here until it goes on there, since others may still have a later one.
     */
    internal fun share(game: GameId) {
        val own = battle?.takeIf { it.game == game }?.course ?: return
        if (shared != null && shared.of(game) == null) shared.bring(own)
    }

    /** The same when this device takes [game] over. A battle of its own that was hidden there is not to come up for all. */
    internal fun takeOver(game: GameId) {
        share(game)
        if (battle?.game == game && shared?.of(game)?.id == "") shared.bring(null)
    }

    /** What went to all, and goes on there from [course], is no longer this device's own. */
    private fun settled(game: GameId, course: Course) {
        val own = battle?.takeIf { it.game == game }?.course ?: return
        if (own.isAs(course) || own.lastFight()?.isAs(course) == true) putAway()
    }

    private fun fought(game: GameId?, was: Course?, now: Course?) {
        if (game != null && was.isFought != now.isFought) onFought(game, now.isFought)
    }

    private fun putAway() {
        keep(file) { clear() }
        battle = null
    }

    private fun keepAside(game: GameId?, courses: List<Course>) {
        if (courses == aside[game].orEmpty()) return
        if (courses.isEmpty()) aside.remove(game) else aside[game] = courses
        keep(putAside) { write(encodedAside()) }
    }

    private fun encodedAside() = courseJson.encodeToString(
        aside.flatMap { (game, courses) -> courses.map { Aside(BATTLE_VERSION, game, it.saved()) } },
    )

    private fun saveSides() = keep(sides) { write(encodedSides()) }

    private fun encodedSides() = courseJson.encodeToString(
        matchups.map { Sides(it.key, it.value, given[it.key].orEmpty()) },
    )

    private fun save(battle: Battle, matchup: Matchup) = keep(file) {
        write(courseJson.encodeToString(Saved(BATTLE_VERSION, battle.game, matchup, battle.course.saved())))
    }

    /** What cannot be saved is still there to go on with: it is only gone, or as it last was, after a restart. */
    private fun keep(file: BattleFile, change: BattleFile.() -> Unit) = try {
        file.change()
    } catch (e: IOException) {
        logger.log(Level.WARNING, "The battle, the sides or a battle set aside were not saved", e)
    }
}
