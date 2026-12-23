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
import orrery.combat.Matchup
import orrery.game.GameId
import orrery.store.BattleFile

/**
 * What is on the combat screens: the two sides, and their battle. Each game has its own sides, and so have the odds
 * opened from home, whose game is null. There is one battle at a time, and only the game it began in shows it.
 *
 * The battle is in its [file] before it is on the screen, with the sides the odds show for it. Building this reads it.
 */
@Stable
class Combatants(private val file: BattleFile) {
    private val matchups = mutableStateMapOf<GameId?, Matchup>()
    private var battle by mutableStateOf<Battle?>(null)

    private class Battle(val game: GameId?, val course: Course)

    @Serializable
    private class Saved(val game: GameId? = null, val matchup: Matchup, val course: SavedCourse)

    init {
        try {
            file.read()?.let { text ->
                val saved = courseJson.decodeFromString<Saved>(text)
                battle = Battle(saved.game, saved.course.course())
                matchups[saved.game] = saved.matchup
            }
        } catch (e: RuntimeException) { // Whatever a file throws, or a battle of another version: then there is none.
            logger.log(Level.WARNING, "The battle cannot be read", e)
        }
    }

    fun matchup(game: GameId?): Matchup = matchups[game] ?: Matchup()

    fun choose(game: GameId?, matchup: Matchup) {
        battle?.takeIf { it.game == game }?.let { save(it, matchup) }
        matchups[game] = matchup
    }

    fun battle(game: GameId?): Course? = battle?.takeIf { it.game == game }?.course

    /** The battle as it now stands, or another one in its place. */
    fun play(game: GameId?, course: Course) {
        val next = Battle(game, course)
        save(next, matchup(game))
        battle = next
    }

    fun done() {
        keep { clear() }
        battle = null
    }

    private fun save(battle: Battle, matchup: Matchup) = keep {
        write(courseJson.encodeToString(Saved(battle.game, matchup, battle.course.saved())))
    }

    /** A battle that cannot be saved is still played: it is only gone, or as it last was, after a restart. */
    private fun keep(change: BattleFile.() -> Unit) = try {
        file.change()
    } catch (e: IOException) {
        logger.log(Level.WARNING, "The battle was not saved", e)
    }
}
