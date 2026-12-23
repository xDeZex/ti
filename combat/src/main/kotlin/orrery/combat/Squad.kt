package orrery.combat

import kotlinx.serialization.Serializable
import orrery.catalog.UnitProfile

@Serializable
enum class ShipState {
    Whole,
    Damaged,
    Lost,

    /** Taken off the table without being destroyed, since nothing can carry it. */
    Removed,
}

/** One ship of a [Fight]. What happens to it, happens to it alone. [id] is its own within its side. */
@Serializable
data class Ship(val id: Int, val state: ShipState = ShipState.Whole) {
    val stands: Boolean get() = state == ShipState.Whole || state == ShipState.Damaged
}

/** The ships of one kind on one side of a [Fight], or what they carry of it: the lost ones too. */
@Serializable
data class Squad(val card: UnitProfile, val ships: List<Ship>) {
    val whole: Int get() = count(ShipState.Whole)
    val damaged: Int get() = count(ShipState.Damaged)
    val lost: Int get() = count(ShipState.Lost)
    val removed: Int get() = count(ShipState.Removed)
    val standing: Int get() = whole + damaged

    /** The most hits it can take before nothing of it is left. */
    val room: Int get() = standing + sustains

    /** The whole ships that can still sustain a hit. */
    internal val sustains: Int get() = if (card.abilities.sustainDamage) whole else 0

    private fun count(state: ShipState) = ships.count { it.state == state }

    /** What is left when its ships among the [losses] have sustained or are gone. */
    fun after(losses: Losses): Squad = copy(
        ships = ships.map {
            when (it.id) {
                in losses.destroyed -> it.copy(state = ShipState.Lost)
                in losses.sustained -> it.copy(state = ShipState.Damaged)
                else -> it
            }
        },
    )
}

/** Without the ships of these [ids], which nothing can carry. */
internal fun Squad.without(ids: Set<Int>): Squad =
    copy(ships = ships.map { if (it.id in ids) it.copy(state = ShipState.Removed) else it })

/**
 * How the owner of a side takes its hits, by [Ship.id]. A ship in both sustains one hit and is lost to another.
 */
@Serializable
data class Losses(val sustained: Set<Int> = emptySet(), val destroyed: Set<Int> = emptySet()) {
    val hits: Int get() = sustained.size + destroyed.size
}
