package orrery.combat

import kotlinx.serialization.Serializable
import orrery.catalog.UnitProfile

/** One die on the table. It hits when [face] is at least [needs], which has the modifiers in it already. */
@Serializable
data class RolledDie(
    val card: UnitProfile,
    val face: Int,
    val needs: Int,
    /** The miss it replaces. */
    val rerolled: Int? = null,
) {
    val hits: Boolean get() = face >= needs
}

/** What [side] rolled in [round]. */
@Serializable
data class Salvo(val round: Int, val side: Side, val dice: List<RolledDie>) {
    val hits: Int get() = dice.count { it.hits }
}
