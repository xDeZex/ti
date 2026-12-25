package orrery.combat

import orrery.catalog.Catalog
import orrery.catalog.RollType
import orrery.catalog.UnitType

/**
 * A planet of an invasion: the [sides] as offered, the attacker's with all that there is to land on it and above it.
 * [troopsKnown] is whether the cargo was entered, without which nobody can say what is still aboard.
 */
data class Invasion(val sides: Matchup, val troopsKnown: Boolean)

/**
 * The planet that the attacker can go on to, or null where there is none. After a space battle that it has won, the
 * first one; after a ground battle that is [under] way in an invasion, another.
 *
 * The sides of the first are the same
 * players with their upgrades and what they keep for a whole game, and of the attacker the units left that matter on a
 * planet, carried ones too, still damaged where they were. What defends the planet is for them to enter, and so are
 * troops that nobody said were carried.
 */
fun Fight.invasion(catalog: Catalog, under: Invasion? = null): Invasion? {
    if (field == Battlefield.Ground) return under?.let { nextPlanet(catalog, it) }
    val isWon = when (val end = ending) {
        is Ending.Won -> end.side == Side.Attacker
        is Ending.Retreated -> end.side == Side.Defender
        is Ending.NoCombat -> end.standing == Side.Attacker
        else -> false
    }
    if (!isWon) return null
    val ground = Matchup(Battlefield.Ground, catalog.same(matchup.attacker), catalog.same(matchup.defender))
    val arriving = units(Side.Attacker)
        .filter { squad ->
            val card = catalog.card(ground.attacker, squad.card.type, ground.field)
            squad.standing > 0 && card != null && catalog.takesPart(card, ground.field, Side.Attacker)
        }
        // Mechs can be among the ships of the Naaz-Rokha and also carried.
        .groupBy { it.card.type }
    val attacker = ground.attacker.copy(
        counts = arriving.mapValues { (_, squads) -> squads.sumOf { it.standing } },
        damaged = arriving.mapValues { (_, squads) -> squads.sumOf { it.damaged } }.filterValues { it > 0 },
    )
    return Invasion(ground.copy(attacker = attacker), troopsKnown = matchup.attacker.cargo != null)
}

/** What [party] takes into another battle of the same invasion, without its units. */
private fun Catalog.same(party: Party) = Party(
    faction = party.faction,
    upgraded = party.upgraded,
    modifiers = party.modifiers - combatModifiers.filter { it.spentInFirstRound }.map { it.id }.toSet(),
    player = party.player,
)

/**
 * Another planet of the invasion [under] way, once this one's battle is over: the troops that did not come down here, and
 * the ships that have not bombarded, since each does that once. Null where all troops were counted and none is left.
 */
private fun Fight.nextPlanet(catalog: Catalog, under: Invasion): Invasion? {
    val offered = under.sides.attacker
    val landed = matchup.attacker
    if (ending == null || offered.faction != landed.faction || offered.player != landed.player) return null
    val fired = salvos.filter { it.side == Side.Attacker && it.roll == RollType.Bombardment }
        .flatMap { salvo -> salvo.dice.map { it.ship } }.toSet()
    val spent = guns[Side.Attacker].orEmpty()
        .associate { squad -> squad.card.type to squad.ships.count { it.id in fired } }
    val counts = offered.counts
        .mapValues { (type, count) -> count - if (type in troops) landed.count(type) else spent[type] ?: 0 }
        .filterValues { it > 0 }
    if (under.troopsKnown && counts.keys.none { it in troops }) return null
    val damaged = offered.damaged.mapValues { (type, count) -> minOf(count, counts[type] ?: 0) }.filterValues { it > 0 }
    val attacker = catalog.same(landed).copy(counts = counts, damaged = damaged)
    val sides = Matchup(Battlefield.Ground, attacker, catalog.same(matchup.defender))
    return Invasion(sides, under.troopsKnown)
}

private val troops = setOf(UnitType.Infantry, UnitType.Mech)
