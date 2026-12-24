package orrery.game.setup

import orrery.catalog.FactionId
import orrery.catalog.Ruleset
import orrery.catalog.TechId
import orrery.catalog.UnitCounts
import orrery.catalog.UnitType
import orrery.game.SeatId
import orrery.game.log.GameState

data class UnitLine(val type: UnitType, val count: Int)

/** [count] technologies to pick by [rule]. [options] is empty when what there is to pick from depends on the game. */
data class TechPick(val count: Int, val rule: String, val options: List<String>)

/** What a faction's player takes and places before the game, in names. */
data class FactionChecklist(
    val faction: FactionId,
    val name: String,
    val commodities: Int,
    val homePlanets: List<String>,
    val units: List<UnitLine>,
    val placement: String,
    val technologies: List<String>,
    val choice: TechPick?,
    /** The name of the breakthrough the faction starts with, by itself or by a galactic event. */
    val startingBreakthrough: String?,
)

/** Null for a faction the catalog does not have. */
fun Ruleset.checklist(id: FactionId): FactionChecklist? {
    val faction = faction(id) ?: return null
    fun technologyName(tech: TechId) = technology(tech)?.name ?: tech.value
    val inGame = technologies().map { it.id }.toSet()
    return FactionChecklist(
        faction = faction.id,
        name = faction.name,
        commodities = faction.commodities,
        homePlanets = faction.homePlanets.map { planet(it)?.name ?: it.value },
        units = faction.startingUnits.counts.lines(),
        placement = faction.startingUnits.placement,
        technologies = faction.startingTech.map(::technologyName),
        choice = faction.startingTechChoice?.let { choice ->
            TechPick(choice.count, choice.rule, choice.options.orEmpty().filter { it in inGame }.map(::technologyName))
        },
        startingBreakthrough = faction.breakthrough.name.takeIf {
            hasBreakthroughs && (startsMobilized || faction.startsWithBreakthrough)
        },
    )
}

/** Null while the seat has no faction. */
fun GameState.checklist(seat: SeatId): FactionChecklist? = seat(seat)?.faction?.let(setup.ruleset::checklist)

private fun UnitCounts.lines(): List<UnitLine> = listOf(
    UnitLine(UnitType.Flagship, flagship),
    UnitLine(UnitType.WarSun, warSun),
    UnitLine(UnitType.Dreadnought, dreadnought),
    UnitLine(UnitType.Carrier, carrier),
    UnitLine(UnitType.Cruiser, cruiser),
    UnitLine(UnitType.Destroyer, destroyer),
    UnitLine(UnitType.Fighter, fighter),
    UnitLine(UnitType.Infantry, infantry),
    UnitLine(UnitType.Mech, mech),
    UnitLine(UnitType.SpaceDock, spaceDock),
    UnitLine(UnitType.Pds, pds),
).filter { it.count > 0 }
