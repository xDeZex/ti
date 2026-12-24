package orrery.app

import orrery.catalog.Catalog
import orrery.catalog.DEFAULT_VP_TARGET
import orrery.catalog.FactionId
import orrery.catalog.RulesetConfig
import orrery.galaxy.Draft
import orrery.galaxy.PLAYERS
import orrery.game.Seat
import orrery.game.SeatId
import orrery.game.setup.defaultSeats

/** What a setup form gives a new draft: the names typed, empty where none is, and the boxes. */
data class DraftSeed(val names: List<String>, val pok: Boolean, val thundersEdge: Boolean)

/** The table a finished draft gives a new game: what the galaxy hands to setup. */
data class DraftedTable(val seats: List<Seat>, val speaker: SeatId, val config: RulesetConfig)

/** The players of this finished draft in table order, the speaker first, each in the colour it had in the draft. */
fun Draft.table(catalog: Catalog): DraftedTable {
    val byPosition = (0 until PLAYERS).sortedBy { checkNotNull(hand(it).position) }
    val places = defaultSeats(PLAYERS)
    val seats = byPosition.zip(places) { player, seat ->
        seat.copy(
            name = settings.name(player),
            color = places[player].color,
            faction = factionOf(player, catalog),
        )
    }
    val config = RulesetConfig(
        settings.boxes.pok,
        settings.boxes.thundersEdge,
        vpTarget = DEFAULT_VP_TARGET,
        galacticEvents = emptySet(),
    )
    return DraftedTable(seats, seats.first().id, config)
}

/** The catalog's id for what [player] drafted: a faction that borrows a home has one for each home. */
private fun Draft.factionOf(player: Int, catalog: Catalog): FactionId {
    val faction = checkNotNull(hand(player).faction)
    val home = checkNotNull(homeOf(faction))
    val variant = catalog.factions.find { it.variantOf?.value == faction.id && it.excludesFaction?.value == home.id }
    return variant?.id ?: FactionId(faction.id)
}
