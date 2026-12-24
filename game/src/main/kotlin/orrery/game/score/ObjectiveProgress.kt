package orrery.game.score

import orrery.catalog.FactionId
import orrery.catalog.ObjectiveCheck
import orrery.catalog.PlanetKind
import orrery.catalog.PlanetTrait
import orrery.catalog.TechColor
import orrery.game.SeatId
import orrery.game.log.GameState
import orrery.game.sheet.faction
import orrery.game.sheet.ownedTechs
import orrery.game.sheet.planetsOf
import orrery.game.sheet.sheet
import orrery.game.sheet.synergyOf

/** How far a seat is with an objective, as far as its sheet tells. A hint: it never decides who may score. */
sealed interface ObjectiveProgress {
    /** [have] of [need]; [atLeast] when something the sheet does not hold could still add to [have]. */
    data class Counted(val have: Int, val need: Int, val atLeast: Boolean = false) : ObjectiveProgress

    /** The sheet is kept but cannot tell, so the table has to. */
    data object Confirm : ObjectiveProgress
}

/** The one faction whose promissory note gives a planet every trait. */
private val Titans = FactionId("titans")

private val researchColors = listOf(TechColor.Blue, TechColor.Green, TechColor.Red, TechColor.Yellow)

/** Whether planets and technologies can tell progress at all; for every other card the table has to. */
fun ObjectiveCheck.isCountedFromSheets(): Boolean = when (this) {
    is ObjectiveCheck.PlanetsControlled ->
        filter != ObjectiveCheck.PlanetFilter.Attachment && filter != ObjectiveCheck.PlanetFilter.Legendary

    is ObjectiveCheck.PlanetsSameTrait, is ObjectiveCheck.UnitUpgradeTechs, is ObjectiveCheck.TechsByColor -> true

    else -> false
}

/**
 * Null when there is nothing to say: the card is not one the sheets can tell, or the seat does not keep the part of
 * its sheet that it asks about. What a faction starts with does not count as keeping it.
 */
fun GameState.objectiveProgress(seat: SeatId, check: ObjectiveCheck): ObjectiveProgress? = when {
    !check.isCountedFromSheets() -> null
    check is ObjectiveCheck.UnitUpgradeTechs || check is ObjectiveCheck.TechsByColor -> techProgress(seat, check)
    else -> planetProgress(seat, check)
}

private fun GameState.techProgress(seat: SeatId, check: ObjectiveCheck): ObjectiveProgress? {
    val sheet = sheet(seat)
    if (sheet.gained.isEmpty() && sheet.lost.isEmpty()) return null
    val colors = ownedTechs(seat).mapNotNull { setup.ruleset.technology(it)?.color }
    return when (check) {
        is ObjectiveCheck.UnitUpgradeTechs -> counted(colors.count { it == TechColor.UnitUpgrade }, check.count)

        is ObjectiveCheck.TechsByColor -> counted(
            colorCounts(colors, synergyOf(seat)).maxOf { counts ->
                researchColors.map { minOf(counts[it] ?: 0, check.perColor) }
                    .sortedDescending()
                    .take(check.colors)
                    .sum()
            },
            check.perColor * check.colors,
        )

        else -> null
    }
}

/** How many technologies each colour has, in every way those of the two [synergy] colours can be shared out. */
private fun colorCounts(colors: List<TechColor>, synergy: List<TechColor>): List<Map<TechColor, Int>> {
    val counts = colors.groupingBy { it }.eachCount()
    if (synergy.isEmpty()) return listOf(counts)
    val (one, other) = synergy
    val shared = (counts[one] ?: 0) + (counts[other] ?: 0)
    return (0..shared).map { counts + (one to it) + (other to shared - it) }
}

private fun GameState.planetProgress(seat: SeatId, check: ObjectiveCheck): ObjectiveProgress? {
    val home = faction(seat)?.homePlanets.orEmpty()
    // Home planets are on the sheet by themselves, so only another one shows that planets are kept track of.
    if (sheet(seat).planets.keys.all { it in home }) return null
    val held = planetsOf(seat).map { it.planet }.filter { it.kind == PlanetKind.Planet }
    return when (check) {
        is ObjectiveCheck.PlanetsSameTrait -> counted(
            PlanetTrait.entries.maxOf { trait -> held.count { trait in it.traits } },
            check.count,
            mayBeMore = setup.seats.any { faction(it.id)?.id == Titans },
        )

        is ObjectiveCheck.PlanetsControlled -> when (check.filter) {
            // Attachments are not on the sheet, and some give a specialty.
            ObjectiveCheck.PlanetFilter.TechSpecialty ->
                counted(held.count { it.techSpecialty.isNotEmpty() }, check.count, mayBeMore = true)

            // The home system of an eliminated seat stays one.
            ObjectiveCheck.PlanetFilter.NonHome -> {
                val factions = setup.seats.map { faction(it.id) }
                val homes = factions.flatMap { it?.homePlanets.orEmpty() }.toSet()
                val outside = held.filter { it.id !in homes }
                if (outside.any { it.factionHome != null } && null in factions) {
                    ObjectiveProgress.Confirm
                } else {
                    counted(outside.size, check.count)
                }
            }

            ObjectiveCheck.PlanetFilter.OtherHome -> {
                val others = setup.seats.filter { it.id != seat }.map { faction(it.id) }
                val homes = others.flatMap { it?.homePlanets.orEmpty() }.toSet()
                val have = held.count { it.id in homes }
                if (have < check.count && null in others) {
                    ObjectiveProgress.Confirm
                } else {
                    counted(have, check.count)
                }
            }

            ObjectiveCheck.PlanetFilter.Attachment, ObjectiveCheck.PlanetFilter.Legendary -> null
        }

        else -> null
    }
}

private fun counted(have: Int, need: Int, mayBeMore: Boolean = false) =
    ObjectiveProgress.Counted(minOf(have, need), need, atLeast = mayBeMore && have < need)
