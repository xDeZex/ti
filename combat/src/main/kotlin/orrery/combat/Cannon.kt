package orrery.combat

import orrery.catalog.CombatEffect
import orrery.catalog.CombatWindow
import orrery.catalog.RollType
import orrery.catalog.UnitAbility

// Space Cannon Offence: before the first round one side fires, and all that comes of it is done before the other does.

/** The units of [side] that a [roll] may be for, of these [ships] and the cannon beside them. */
internal fun Fight.shooters(side: Side, roll: RollType, ships: List<Squad> = squads(side)): List<Squad> = when (roll) {
    RollType.SpaceCannon -> (ships + guns[side].orEmpty())
        .filterNot { powers(side.enemy).disables(it.card, UnitAbility.SpaceCannon) }

    // Only ships bombard: what has landed fights.
    RollType.Bombardment -> guns[side].orEmpty().filter { it.card.isShip }

    RollType.Combat, RollType.AntiFighterBarrage, RollType.Ambush -> ships
}

/** A standing ship of [side] keeps cannon from firing at it. */
internal fun Fight.isScreened(side: Side): Boolean = squads(side).any { squad ->
    squad.standing > 0 &&
        powers(side).of(squad.card).any { it is CombatEffect.PreventUse && UnitAbility.SpaceCannon in it.ability }
}

/**
 * The rolls that units beside the fight make too. One side makes them by itself, all that comes of it done before
 * anything else.
 */
val firedFromBeside = setOf(RollType.SpaceCannon, RollType.Bombardment)

/** The side that the current [Exchange] has fired at with cannon or bombardment, or null when it is about another roll. */
internal val Fight.shotAt: Side? get() = exchanged.lastOrNull()?.takeIf { it.roll in firedFromBeside }?.side?.enemy

fun Fight.isAwaited(side: Side, roll: RollType): Boolean =
    FightStep.Roll(side, roll) in steps && toRoll(side, roll).isNotEmpty()

/** One play says both, and an ambush comes after the cannon. */
fun Fight.holdsFire(side: Side): Boolean {
    val leavesOutAmbush = toRoll(side, RollType.Ambush).isNotEmpty() && !isAwaited(side, RollType.Ambush) &&
        salvos.none { it.side == side && it.roll == RollType.Ambush }
    return plays.count { it.play == Play.HoldFire(side) } > if (leavesOutAmbush) 1 else 0
}

internal fun cannonSteps(): List<FightStep> = Side.entries.flatMap {
    listOf(
        FightStep.Roll(it, RollType.SpaceCannon),
        FightStep.Window(CombatWindow.AfterUnitAbilityRoll),
    )
}

/** The hits that a card cancels for [side] whenever it is fired at as now, if it was put on that side. */
internal fun Fight.cancelledByCard(side: Side): Reply? = powers(side).effect<CombatEffect.CancelHits>()
    ?.takeIf { exchanged.last().roll in it.rolls }
    ?.let { Reply.Played(side, Play.CancelHits(side, it.value.fixed)) }
