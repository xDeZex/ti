package orrery.app

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.logging.Level
import kotlinx.serialization.Serializable
import okio.IOException
import orrery.app.ui.combat.Course
import orrery.app.ui.combat.SavedCourse
import orrery.app.ui.combat.courseJson
import orrery.app.ui.combat.shared
import orrery.combat.Matchup
import orrery.game.GameId
import orrery.store.BattleFile

/**
 * Of the battle in its file. It goes up with every release whose battles do not go on from those of the last one, also
 * where the old text can still be read: what is missing in it would pass for nothing. A file of another version is no
 * battle. The first one, of 0.162, had no number.
 */
internal const val BATTLE_VERSION = 4

/**
 * What is on the combat screens: the two sides, and their battle. Each game has its own sides, and so have the odds
 * opened from home, whose game is null. There is one battle at a time, and only the game it began in shows it.
 *
 * The battle is in its [file] before it is on the screen, with the sides the odds show for it. Building this reads it.
 *
 * @param shared has the battle of a shared game instead, which is beside the one here
 */
@Stable
class Combatants internal constructor(private val file: BattleFile, internal val shared: SharedBattles? = null) {
    private val matchups = mutableStateMapOf<GameId?, Matchup>()
    private var battle by mutableStateOf<Battle?>(null)

    private class Battle(val game: GameId?, val course: Course)

    /** [version] has no default: a file without one is older than all that have it. */
    @Serializable
    private class Saved(val version: Int, val game: GameId? = null, val matchup: Matchup, val course: SavedCourse)

    init {
        shared?.onSettled = ::settled
        try {
            file.read()?.let { text ->
                val saved = courseJson.decodeFromString<Saved>(text)
                require(saved.version == BATTLE_VERSION) { "It has version ${saved.version}, not $BATTLE_VERSION" }
                battle = Battle(saved.game, saved.course.course())
                matchups[saved.game] = saved.matchup
            }
        } catch (e: RuntimeException) { // Whatever a file throws, or a battle of another version: then there is none.
            logger.log(Level.WARNING, "The battle cannot be read", e)
        }
    }

    /** Where nobody has chosen the sides on this device, those of the battle that others began. */
    fun matchup(game: GameId?): Matchup = matchups[game] ?: shared?.of(game)?.course?.now?.matchup ?: Matchup()

    fun choose(game: GameId?, matchup: Matchup) {
        battle?.takeIf { it.game == game }?.let { save(it, matchup) }
        matchups[game] = matchup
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
        val next = Battle(game, course)
        save(next, matchup(game))
        battle = next
        return true
    }

    /** Puts the battle away that was [seen] in [game]. */
    fun done(game: GameId? = null, seen: Course? = battle(game)) {
        if (shared?.of(game) != null) {
            shared.play(null, seen)
            return
        }
        putAway()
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

    private fun putAway() {
        keep { clear() }
        battle = null
    }

    private fun save(battle: Battle, matchup: Matchup) = keep {
        write(courseJson.encodeToString(Saved(BATTLE_VERSION, battle.game, matchup, battle.course.saved())))
    }

    /** A battle that cannot be saved is still played: it is only gone, or as it last was, after a restart. */
    private fun keep(change: BattleFile.() -> Unit) = try {
        file.change()
    } catch (e: IOException) {
        logger.log(Level.WARNING, "The battle was not saved", e)
    }
}
