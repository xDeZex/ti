package orrery.combat

import orrery.catalog.CombatEffect
import orrery.catalog.CombatWindow
import orrery.catalog.RollType
import orrery.catalog.UnitType

// The start of combat, before the barrage. Abilities take turns from the attacker on, each finished before the next.

/** Assault Cannon of both sides, then an ambush of either; where nobody has one, none of it waits. */
internal fun openingSteps(): List<FightStep> =
    listOf(Side.Defender, Side.Attacker).map { FightStep.Settle(it, Aftermath.Assault) } + Side.entries.flatMap {
        listOf(
            FightStep.Roll(it, RollType.Ambush),
            FightStep.Window(CombatWindow.StartOfSpaceCombat, again = true),
        )
    }

private fun Fight.shipsOfTheLine(side: Side) = squads(side).filter { it.card.type != UnitType.Fighter }

/** Whether Assault Cannon takes a ship of side [on] as things stand. */
internal fun Fight.isAssaulted(on: Side): Boolean = powers(on.enemy).effect<CombatEffect.DestroyUnit>() != null &&
    shipsOfTheLine(on.enemy).sumOf { it.standing } >= ASSAULT_SHIPS

/** The ships that Assault Cannon can take from [side], the ones to go first at the front. */
internal fun Fight.assaultable(side: Side): List<Ship> = shipsOfTheLine(side)
    .sortedWith(compareBy(lossOrder) { it.card })
    .flatMap { squad -> squad.ships.filter { it.stands }.sortedBy { it.state == ShipState.Whole } }

/** The dice of an ambush by [side]: of the ships that can take part, those that hit best. */
internal fun Fight.ambushers(side: Side): List<DueDie> {
    val ambush = powers(side).effect<CombatEffect.RollForHits>() ?: return emptyList()
    val able = squads(side).filter { it.card.type.selector in ambush.units }.flatMap { squad ->
        val needs = checkNotNull(squad.card.combat).hitsOn
        squad.ships.filter { it.stands }.map { DueDie(squad.card, it.id, needs) }
    }
    return able.sortedBy { it.needs }.take(ambush.maxUnits ?: able.size)
}

/** Whether the dice of an ambush lie there and their hits are not handed out yet. */
internal val Fight.isAmbushed: Boolean
    get() = exchange.handedOut == null && exchanged.lastOrNull()?.roll == RollType.Ambush

/** The rolls that their owner need not make. */
internal val optionalRolls = setOf(RollType.SpaceCannon, RollType.Ambush)
