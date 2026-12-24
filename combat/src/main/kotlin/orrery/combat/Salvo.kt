package orrery.combat

import kotlinx.serialization.Serializable
import orrery.catalog.RollType
import orrery.catalog.UnitProfile

/** One die on the table. It hits when [face] with [plus] is at least [needs], which has the other modifiers in it. */
@Serializable
data class RolledDie(
    val card: UnitProfile,
    val face: Int,
    val needs: Int,
    /** The face it replaces, the last one if there were more. */
    val rerolled: Int? = null,
    /** The [Ship.id] of the ship that rolled it; null when no ship of the battle did. */
    val ship: Int? = null,
    /** What was put on this one die. */
    val plus: Int = 0,
    val critical: Critical? = null,
    /** Its hits go to non-fighter ships while there are any. */
    val nonFighterFirst: Boolean = false,
    /** Which of its ship's dice it is, and how often that has been rolled again. */
    val number: Int = 0,
    val again: Int = 0,
) {
    val hits: Boolean get() = face + plus >= needs

    /** The hits it makes, those for its natural face included. */
    val worth: Int get() = (if (hits) 1 else 0) + (critical?.takeIf { face >= it.natural }?.hits ?: 0)
}

/** What [side] rolled in [round]. A new kind of roll has its own [roll]. */
@Serializable
data class Salvo(
    val round: Int,
    val side: Side,
    val dice: List<RolledDie>,
    val roll: RollType = RollType.Combat,
    /** How many replies the [Exchange] had when it was rolled: its ships are those of that moment. */
    val after: Int = 0,
    /** What a card multiplies its hits by. */
    val times: Int = 1,
) {
    val hits: Int get() = dice.sumOf { it.worth } * times
}
