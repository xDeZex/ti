package orrery.combat

import orrery.catalog.Catalog
import orrery.catalog.UnitProfile
import orrery.catalog.UnitType

/** The units put on [side], as the cards they are played with. */
private fun Catalog.cards(matchup: Matchup, side: Side): Map<UnitProfile, Int> {
    val party = matchup.party(side)
    return party.counts.entries.filter { it.value > 0 }.sortedBy { it.key }.mapNotNull { (type, count) ->
        card(party, type, matchup.field)?.let { it to count }
    }.toMap()
}

/** Null until this is a space battle with a ship on each side. */
fun Matchup.fight(catalog: Catalog, seed: Long): Fight? {
    if (field != Battlefield.Space) return null
    fun units(side: Side): List<Squad> {
        val cards = catalog.cards(this, side).filterKeys { it.isShip }.toList()
            .sortedWith(compareBy(lossOrder.reversed()) { it.first })
        var next = 0
        val ships = cards.map { (card, count) ->
            val hurt = minOf(party(side).damaged[card.type] ?: 0, catalog.mostDamaged(party(side), card.type, field))
            Squad(card, List(count) { Ship(next++, if (it < hurt) ShipState.Damaged else ShipState.Whole) })
        }
        val carried = catalog.carried(party(side)).map { (card, count) -> Squad(card, List(count) { Ship(next++) }) }
        return if (ships.isEmpty()) ships else ships + carried
    }
    fun guns(side: Side, clearOf: List<Squad>): List<Squad> {
        var next = clearOf.sumOf { it.ships.size }
        return catalog.cards(this, side).filterKeys { !it.isShip && it.abilities.spaceCannon != null }
            .map { (card, count) -> Squad(card, List(count) { Ship(next++) }) }
    }
    val attackers = units(Side.Attacker)
    val defenders = units(Side.Defender)
    if (attackers.isEmpty() || defenders.isEmpty()) return null
    val powers = Side.entries.associateWith { catalog.powers(this, it, catalog.shipsOf(party(it))) }
    val docks = Side.entries.filter { party(it).cargo?.spaceDock == true }.mapNotNull { side ->
        catalog.card(party(side), UnitType.SpaceDock, field)?.let { side to it }
    }.toMap()
    val guns = mapOf(Side.Attacker to guns(Side.Attacker, attackers), Side.Defender to guns(Side.Defender, defenders))
        .filterValues { it.isNotEmpty() }
    return Fight(this, attackers, defenders, seed, powers = powers, guns = guns, docks = docks).begin()
}

/** The ground forces on board, as they are when they do not fight as ships. */
private fun Catalog.carried(party: Party): List<Pair<UnitProfile, Int>> {
    val cargo = party.cargo ?: return emptyList()
    return listOf(UnitType.Mech to cargo.mechs, UnitType.Infantry to cargo.infantry).filter { it.second > 0 }
        .mapNotNull { (type, count) -> card(party, type, Battlefield.Ground)?.let { it to count } }
}

/** Every ship that [party] can have, also one that joins later. */
private fun Catalog.shipsOf(party: Party): List<UnitProfile> =
    units.filter { it.current && it.isShip && (it.factionId == null || it.factionId == party.faction) }

/** What the odds count and [Fight] does not play yet. */
private val leftOut = setOf("ambush", "asc")

/** What this battle has that [Fight] leaves out: names of modifiers and unit texts, each once. */
fun Catalog.notPlayed(matchup: Matchup): List<String> {
    val cards = Side.entries.associateWith { cards(matchup, it).keys }
    val all = cards.values.flatten()
    val chosen = Side.entries.flatMap { side ->
        val party = matchup.party(side)
        choices(matchup.field, side, party.faction).filter { it.id in party.modifiers }
    }
    val passive = Side.entries.flatMap { passives(matchup.field, it, matchup.party(it).faction) }
    val texts = all.flatMap { textModifiers(it, matchup.field) }
    return (chosen + passive + texts).filter { it.id.value in leftOut }.map { it.name }.distinct()
}
