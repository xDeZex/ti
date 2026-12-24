package orrery.combat

import orrery.catalog.CombatEffect
import orrery.catalog.CombatWindow
import orrery.catalog.RollType
import orrery.catalog.UnitAbility

// Space Cannon Offence: before the first round one side fires, and all that comes of it is done before the other does.

/** The units of [side] that a [roll] may be for, of these [ships] and the cannon beside them. */
internal fun Fight.shooters(side: Side, roll: RollType, ships: List<Squad> = squads(side)): List<Squad> =
    if (roll == RollType.SpaceCannon) ships + guns[side].orEmpty() else ships

/** A standing ship of [side] keeps cannon from firing at it. */
internal fun Fight.isScreened(side: Side): Boolean = squads(side).any { squad ->
    squad.standing > 0 &&
        powers(side).of(squad.card).any { it is CombatEffect.PreventUse && UnitAbility.SpaceCannon in it.ability }
}

/** The side that the cannon of the current [Exchange] have fired at, or null when it is about another roll. */
internal val Fight.shotAt: Side? get() = exchanged.lastOrNull()?.takeIf { it.roll == RollType.SpaceCannon }?.side?.enemy

internal fun cannonSteps(): List<FightStep> = Side.entries.flatMap {
    listOf(
        FightStep.Roll(it, RollType.SpaceCannon),
        FightStep.Window(CombatWindow.AfterUnitAbilityRoll),
    )
}

/** The hits that a card cancels for [side] whenever cannon fire at it, if it was put on that side. */
internal fun Fight.cancelledByCard(side: Side): Reply? = powers(side).effect<CombatEffect.CancelHits>()
    ?.takeIf { RollType.SpaceCannon in it.rolls }
    ?.let { Reply.Played(side, Play.CancelHits(side, it.value.fixed)) }
