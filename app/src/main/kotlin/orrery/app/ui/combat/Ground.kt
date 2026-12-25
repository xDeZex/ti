package orrery.app.ui.combat

import orrery.catalog.RollType
import orrery.catalog.label
import orrery.combat.Battlefield
import orrery.combat.Ending
import orrery.combat.Fight
import orrery.combat.FightStep
import orrery.combat.Side
import orrery.combat.hitsThrownBack
import orrery.combat.isBeforeLanding
import orrery.combat.isShielded
import orrery.combat.takesOverStructures

// What is said of a battle for a planet and of none in space.

/** Whether a [roll] here is one of those before the first round. */
internal fun Fight.isOpening(roll: RollType): Boolean = when (roll) {
    RollType.SpaceCannon -> true

    // Harrow comes at the end of a round.
    RollType.Bombardment -> if (step is FightStep.Roll) !hasBegun else isBeforeLanding

    RollType.Combat, RollType.AntiFighterBarrage, RollType.Ambush -> false
}

/** The heading of a [roll] before the first round, or null for one that is part of a round. */
internal fun Fight.opening(roll: RollType): String? = when {
    !isOpening(roll) -> null
    roll == RollType.Bombardment -> "Bombardment"
    else -> "Space cannon"
}

/**
 * As the [opening] of the roll at this [moment]. A bombardment that misses leads straight to the first round, which must
 * not show before its dice lie.
 */
internal fun Course.opening(moment: Moment): String? {
    val roll = roll(moment)
    val isLanding = moment is Moment.Rolling && roll == RollType.Bombardment && now.exchange.round == 0
    return if (isLanding) "Bombardment" else now.opening(roll)
}

private val Fight.wouldBombard: Boolean
    get() = guns[Side.Attacker].orEmpty().any { it.card.isShip && it.card.abilities.bombardment != null }

/** Why [side] has rolled no dice of a bombardment, or null when it has yet to. */
internal fun Fight.withoutBombardment(side: Side): String? = when {
    side == Side.Defender || !wouldBombard -> "no bombardment"
    isShielded(Side.Defender) -> "stopped by the shield"
    else -> null
}

/** What happened on the ground without anyone's word. */
internal fun Fight.onTheGround(): List<String> {
    if (field != Battlefield.Ground) return emptyList()
    val isStopped = round == 1 && salvos.isEmpty() && wouldBombard && isShielded(Side.Defender)
    return listOfNotNull("The planetary shield stops the bombardment".takeIf { isStopped }) +
        Side.entries.mapNotNull { side ->
            hitsThrownBack(side).takeIf { it > 0 }?.let { "${side.label} throws back ${hitsText(it)}" }
        }
}

/** Whose the planet is after the [ending], and what that does to the structures on it. */
internal fun Fight.planet(ending: Ending): List<String> {
    if (field != Battlefield.Ground) return emptyList()
    val isTaken = ending == Ending.Won(Side.Attacker) || ending == Ending.NoCombat(Side.Attacker)
    val structures = guns[Side.Defender].orEmpty().filter { it.card.isStructure && it.standing > 0 }
    return when {
        ending == Ending.Draw -> listOf("Whose the planet is, the table decides")

        // It changes hands only when the defender's units are gone.
        ending == Ending.Stalemate -> listOf("The defender keeps the planet", "Unless the table agrees otherwise")

        !isTaken -> listOf("The defender keeps the planet")

        structures.isEmpty() -> listOf("The attacker takes the planet")

        // Which card they become depends on the attacker's upgrades.
        takesOverStructures -> listOf(
            "The attacker takes the planet",
            "Replaced by the attacker's own: ${structures.joinToString { "${it.standing} ${it.card.type.label}" }}",
        )

        else -> listOf(
            "The attacker takes the planet",
            "Destroyed on it: ${structures.joinToString { "${it.standing} ${it.card.name}" }}",
        )
    }
}
