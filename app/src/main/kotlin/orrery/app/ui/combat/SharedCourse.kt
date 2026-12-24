package orrery.app.ui.combat

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import orrery.catalog.Catalog
import orrery.combat.Fight
import orrery.combat.FightCommand
import orrery.combat.Matchup
import orrery.combat.Party
import orrery.combat.Play
import orrery.combat.Side
import orrery.combat.fight

/**
 * A [Course] as it goes to other devices: what was done, from which every state and every die follows there as well.
 *
 * @property seed what the dice come from, until an act draws another one
 * @property mark how it stands after the [acts]: a device whose rules or cards are others comes to something else, and
 *   must not show that
 */
@Serializable
internal class SharedCourse(
    private val matchup: Matchup,
    private val seed: Long,
    private val acts: List<CourseAct>,
    private val mark: String,
) {
    /**
     * The course as it was, for a device that showed [before] until now. Throws a [RuntimeException] when this is none.
     */
    fun course(catalog: Catalog, before: Course?): Course {
        require(isWithinLimits(catalog)) { "No table has such a battle" }
        // The numbers of a play have their bounds in the battle itself, but a ship that joins brings its own card.
        require(joining().all { it.card in catalog.units }) { "A ship joins that there is not" }
        val start = requireNotNull(matchup.fight(catalog, seed)) { "These two cannot fight" }
        val course = Course(start, acts).seenAfter(before)
        require(course.now.mark() == mark) { "It comes to something else on this device" }
        return course.checked()
    }

    /** Whether others take it: it is not too large, nor has it gone on for too long. */
    fun isWithinLimits(catalog: Catalog): Boolean = isWithinLimits(catalog, matchup, acts)

    private fun joining() = acts.flatMap { (it as? CourseAct.Commands)?.commands.orEmpty() }
        .mapNotNull { (it as? FightCommand.Play)?.play as? Play.Add }
}

/** Null for a battle that has lost the acts it came from: other devices could not follow it. */
internal fun Course.shared(): SharedCourse? =
    origin()?.let { (start, acts) -> SharedCourse(start.matchup, start.seed, acts, now.mark()) }

private fun Fight.mark(): String = "$round.$moment" + Side.entries.joinToString("") { side ->
    squads(side).flatMap { it.ships }.joinToString("", prefix = "/") { "${it.state.ordinal}" }
} + "/" + rolled()

/**
 * What the dice did, what is due and how it ended, as one short number: a battle must stay small. The same on every
 * device, which the hash of the text is and that of the values is not.
 */
private fun Fight.rolled(): String {
    // Not the card itself, whose name another version may spell differently.
    val dice = salvos.flatMap { salvo -> salvo.dice.map { listOf(it.ship ?: -1, it.face, it.needs, it.worth) } }
    return courseJson.encodeToString(Triple(dice, steps, ending)).hashCode().toString(16)
}
