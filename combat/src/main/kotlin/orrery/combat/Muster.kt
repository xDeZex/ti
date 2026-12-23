package orrery.combat

import orrery.catalog.Catalog
import orrery.catalog.UnitProfile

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
    fun squads(side: Side): List<Squad> {
        val cards = catalog.cards(this, side).filterKeys { it.isShip }.toList()
            .sortedWith(compareBy(lossOrder.reversed()) { it.first })
        var next = 0
        return cards.map { (card, count) ->
            val hurt = minOf(party(side).damaged[card.type] ?: 0, catalog.mostDamaged(party(side), card.type, field))
            Squad(card, List(count) { Ship(next++, if (it < hurt) ShipState.Damaged else ShipState.Whole) })
        }
    }
    val attackers = squads(Side.Attacker)
    val defenders = squads(Side.Defender)
    if (attackers.isEmpty() || defenders.isEmpty()) return null
    return Fight(this, attackers, defenders, seed).begin()
}

/** What this battle has that [Fight] leaves out: names of abilities, modifiers and unit texts, each once. */
fun Catalog.notPlayed(matchup: Matchup): List<String> {
    val cards = Side.entries.associateWith { cards(matchup, it).keys }
    val all = cards.values.flatten()
    val abilities = listOfNotNull(
        "Space cannon".takeIf { all.any { it.abilities.spaceCannon != null } },
        "Anti-fighter barrage".takeIf { all.any { it.abilities.antiFighterBarrage != null } },
    )
    val chosen = Side.entries.flatMap { side ->
        val party = matchup.party(side)
        choices(matchup.field, side, party.faction).filter { it.id in party.modifiers }
    }
    val passive = Side.entries.flatMap { passives(matchup.field, it, matchup.party(it).faction) }
    val texts = all.flatMap { textModifiers(it, matchup.field) }
    return (abilities + (chosen + passive + texts).map { it.name }).distinct()
}
