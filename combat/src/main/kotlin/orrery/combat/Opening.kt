package orrery.combat

import orrery.catalog.CombatEffect
import orrery.catalog.CombatWindow
import orrery.catalog.RollType
import orrery.catalog.UnitProfile
import orrery.catalog.UnitType

// The start of combat, before the barrage. Abilities take turns from the attacker on, each finished before the next.

/** What works at the start of combat, in the order in which a side that has both uses them. */
internal enum class StartAbility { AssaultCannon, Ambush }

/** Whose turn it is with what: the sides alternate, one ability each, until both have used [all] of theirs. */
internal fun startTurns(all: (Side) -> List<StartAbility>): List<Pair<Side, StartAbility>> {
    val own = Side.entries.associateWith(all)
    return StartAbility.entries.indices.flatMap { turn ->
        Side.entries.mapNotNull { side -> own.getValue(side).getOrNull(turn)?.let { side to it } }
    }
}

/** Those that a side has, by whether it has the effect of each. */
internal fun startAbilities(assault: CombatEffect.DestroyUnit?, ambush: CombatEffect.RollForHits?) = listOfNotNull(
    StartAbility.AssaultCannon.takeIf { assault != null },
    StartAbility.Ambush.takeIf { ambush != null },
)

internal fun Fight.openingSteps(): List<FightStep> =
    startTurns { startAbilities(powers(it).effect(), powers(it).effect()) }.flatMap { (side, ability) ->
        val step = when (ability) {
            StartAbility.AssaultCannon -> FightStep.Settle(side.enemy, Aftermath.Assault)
            StartAbility.Ambush -> FightStep.Roll(side, RollType.Ambush)
        }
        listOf(step, FightStep.Window(CombatWindow.StartOfSpaceCombat, again = true))
    }

private fun Fight.shipsOfTheLine(side: Side) = squads(side).filter { it.card.type != UnitType.Fighter }

/** Whether Assault Cannon takes a ship of side [on] as things stand. */
internal fun Fight.isAssaulted(on: Side): Boolean =
    powers(on.enemy).canAssault(shipsOfTheLine(on.enemy).sumOf { it.standing })

/** The data gives Assault Cannon's condition in words only. */
private const val ASSAULT_SHIPS = 3

/** Whether this side has Assault Cannon and enough non-fighter ships, [bigShips], for it. */
internal fun Powers.canAssault(bigShips: Int): Boolean =
    effect<CombatEffect.DestroyUnit>() != null && bigShips >= ASSAULT_SHIPS

/** The ships that Assault Cannon can take from [side], the ones to go first at the front. */
internal fun Fight.assaultable(side: Side): List<Ship> = shipsOfTheLine(side)
    .sortedWith(compareBy(lossOrder) { it.card })
    .flatMap { squad -> squad.ships.filter { it.stands }.sortedBy { it.state == ShipState.Whole } }

/** The dice of an ambush by [side]. */
internal fun Fight.ambushers(side: Side): List<DueDie> {
    val ambush = powers(side).effect<CombatEffect.RollForHits>() ?: return emptyList()
    val ships = squads(side).flatMap { squad -> squad.ships.filter { it.stands }.map { squad.card to it.id } }
    return ambush.shooters(ships) { it.first }.map { (ship, needs) -> DueDie(ship.first, ship.second, needs) }
}

/** Who rolls in an ambush, with what each hits on: of the [ships] that can take part, those that hit best. */
internal fun <T> CombatEffect.RollForHits.shooters(ships: List<T>, card: (T) -> UnitProfile): List<Pair<T, Int>> =
    ships.filter { card(it).type.selector in units }.map { it to checkNotNull(card(it).combat).hitsOn }
        .sortedBy { (_, hitsOn) -> hitsOn }.take(maxUnits ?: ships.size)

/** Whether the dice of an ambush lie there and their hits are not handed out yet. */
internal val Fight.isAmbushed: Boolean
    get() = exchange.handedOut == null && exchanged.lastOrNull()?.roll == RollType.Ambush

/** Nobody has to bombard, fire space cannon or make an ambush. So in Fast as well each side is asked. */
val RollType.isOptional: Boolean get() = this == RollType.Ambush || this in firedFromBeside
