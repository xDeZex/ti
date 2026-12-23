package orrery.game.sheet

import orrery.catalog.Faction
import orrery.catalog.FactionId
import orrery.catalog.Ruleset
import orrery.catalog.TechId
import orrery.catalog.Technology
import orrery.game.SeatId
import orrery.game.log.GameState
import orrery.game.setup.seat

private val Muaat = FactionId("muaat")
private val WarSun = TechId("ws")
private val Fighter2 = TechId("ff2")

fun GameState.sheet(seat: SeatId): Sheet = sheets.sheets[seat] ?: Sheet()

fun GameState.count(seat: SeatId, counter: Counter): Int =
    sheet(seat).counters[counter] ?: setup.ruleset.startingCount(counter)

/** The seat's faction sheet; null while none is chosen. */
fun GameState.faction(seat: SeatId): Faction? {
    val id = seat(seat)?.faction ?: return null
    return setup.ruleset.faction(id)
}

/**
 * The technologies the seat owns: those it started with, by its faction or a galactic event, and those taken since,
 * less those given up.
 */
fun GameState.ownedTechs(seat: SeatId): List<TechId> {
    val sheet = sheet(seat)
    val starting = faction(seat)?.startingTech.orEmpty()
    return (starting + eventTechs(seat) + sheet.gained).distinct().filterNot { it in sheet.lost }
}

private fun GameState.eventTechs(seat: SeatId): List<TechId> {
    val rules = setup.ruleset
    // Muaat is compensated instead.
    val warSun = WarSun.takeIf { rules.startsWithWarSuns && faction(seat)?.id != Muaat }
    val fighter = if (rules.startsWithFighterUpgrade) {
        val owner = techOwner(seat)
        technologiesFor(seat)
            .find { (it.id == Fighter2 || it.unitUpgradeOf == Fighter2) && (it.factionId ?: owner) == owner }?.id
    } else {
        null
    }
    return listOfNotNull(warSun, fighter)
}

/**
 * The technologies this seat could ever have in this game: everyone's and its faction's own, without the
 * generic unit upgrades that its own replace. Nekro can also copy those of the other factions at the table.
 */
fun GameState.technologiesFor(seat: SeatId): List<Technology> {
    // By owner rather than the sheet's list, which names only the newest printings.
    val owner = techOwner(seat)
    val copied = if (owner == Nekro) setup.seats.mapNotNull { techOwner(it.id) }.toSet() - Nekro else emptySet()
    val (own, others) = setup.ruleset.technologies()
        .filter { it.factionId == null || it.factionId == owner || it.factionId in copied }
        .partition { it.factionId != null && it.factionId == owner }
    val replaced = own.mapNotNull { it.unitUpgradeOf }.toSet()
    return others.filterNot { it.id in replaced } + own
}

/** The faction id the seat's own technologies go by. */
private fun GameState.techOwner(seat: SeatId): FactionId? = faction(seat)?.let { it.ruleFactionId ?: it.id }

/** The name on the card, or the id of one this game does not know. */
fun GameState.techName(id: TechId): String = setup.ruleset.technology(id)?.name ?: id.value

/** What a seat begins with: its command tokens, and nothing to spend. */
internal fun Ruleset.startingCount(counter: Counter): Int = when (counter) {
    Counter.Tactic -> startingCommandTokens.tactic
    Counter.Fleet -> startingCommandTokens.fleet
    Counter.Strategy -> startingCommandTokens.strategy
    Counter.TradeGoods, Counter.Commodities -> 0
}
