package orrery.combat

import orrery.catalog.Catalog
import orrery.catalog.UnitType

/**
 * The sides of the invasion that can follow a space battle which the attacker has won, or null where none can: the same
 * players with their upgrades and what they keep for a whole game, and the ships left that can bombard. Who lands, and
 * what is on the planet, is for them to enter.
 */
fun Fight.landing(catalog: Catalog): Matchup? {
    val isWon = when (val end = ending) {
        is Ending.Won -> end.side == Side.Attacker
        is Ending.Retreated -> end.side == Side.Defender
        is Ending.NoCombat -> end.standing == Side.Attacker
        else -> false
    }
    if (field != Battlefield.Space || !isWon) return null
    fun same(party: Party) = Party(
        faction = party.faction,
        upgraded = party.upgraded,
        modifiers = party.modifiers.filterNot { it.value in spentInFirstRound }.toSet(),
        player = party.player,
    )
    val ground = Matchup(Battlefield.Ground, same(matchup.attacker), same(matchup.defender))
    val bombarding: Map<UnitType, Int> = squads(Side.Attacker)
        .filter { it.standing > 0 && it.card.abilities.bombardment != null }
        .filter { squad ->
            val card = catalog.card(ground.attacker, squad.card.type, ground.field)
            card != null && catalog.takesPart(card, ground.field, Side.Attacker)
        }
        .associate { it.card.type to it.standing }
    return ground.copy(attacker = ground.attacker.copy(counts = bombarding))
}
