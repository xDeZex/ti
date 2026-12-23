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
) {
    val hits: Boolean get() = face + plus >= needs
}

/** What [side] rolled in [round]. A new kind of roll has its own [roll]. */
@Serializable
data class Salvo(val round: Int, val side: Side, val dice: List<RolledDie>, val roll: RollType = RollType.Combat) {
    val hits: Int get() = dice.count { it.hits }
}
