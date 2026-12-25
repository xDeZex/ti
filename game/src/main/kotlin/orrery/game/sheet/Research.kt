package orrery.game.sheet

import orrery.catalog.Planet
import orrery.catalog.TechColor
import orrery.catalog.TechSpecialty
import orrery.catalog.Technology
import orrery.catalog.inheritanceCost
import orrery.catalog.keepsSpecialties
import orrery.catalog.mayResearch
import orrery.catalog.skippedPrerequisites
import orrery.game.SeatId
import orrery.game.event.TechGained
import orrery.game.frontier.breakthrough
import orrery.game.frontier.hasBreakthrough
import orrery.game.log.Advice
import orrery.game.log.GameState

/**
 * One technology a seat does not own.
 *
 * @property now the seat can research it as things stand
 * @property exhaust the planets whose specialties it would have to exhaust for that
 * @property missing how many technologies of each colour it lacks even with every ready specialty
 * @property inheritanceCost the resources for which Inheritance Systems researches it in spite of [missing];
 *     null where that card does not help
 */
data class ResearchOption(
    val tech: Technology,
    val now: Boolean,
    val exhaust: List<Planet>,
    val missing: Map<TechColor, Int>,
    val inheritanceCost: Int? = null,
)

/**
 * What the seat does not own yet: first what it can research without exhausting a planet, then with, then the
 * rest; within each by colour.
 */
fun GameState.researchOptions(seat: SeatId): List<ResearchOption> {
    val owned = ownedTechs(seat).toSet()
    // A double-sided card shows the face that a faction at the table has on its sheet.
    val shown = setup.seats.flatMap { faction(it.id)?.factionTechs.orEmpty() }.toSet()
    return technologiesFor(seat)
        .filter { it.id !in owned && (it.flipSideId == null || it.id in shown) }
        .map { researchOption(seat, it) }
        .sortedWith(
            compareBy<ResearchOption>({ !it.now }, { it.exhaust.isNotEmpty() }, { it.tech.color })
                .thenBy { it.missing.values.sum() }
                .thenBy { it.tech.name },
        )
}

internal fun GameState.adviseTech(event: TechGained): List<Advice> {
    val tech = setup.ruleset.technology(event.tech)
    val faction = faction(event.seat)?.id
    if (!setup.ruleset.mayResearch(faction)) {
        // Another faction's technology is one it copied, which is how it comes by those.
        if (tech?.factionId != null && tech.factionId != faction) return emptyList()
        return listOf(Advice("nekro", "Nekro cannot research, so add this only if something else gave it."))
    }
    if (tech == null) return emptyList()
    val option = researchOption(event.seat, tech)
    if (option.missing.isEmpty()) return emptyList()
    val lacking = option.missing.entries.joinToString(" and ") { (color, count) -> "$count ${color.name.lowercase()}" }
    val inheritance = option.inheritanceCost?.let {
        " Inheritance Systems can research it all the same: exhaust it and pay $it resources."
    }.orEmpty()
    return listOf(Advice("prerequisites", "${tech.name} still lacks $lacking among its prerequisites.$inheritance"))
}

private fun GameState.researchOption(seat: SeatId, tech: Technology): ResearchOption {
    val owned = ownedTechs(seat)
    val needs = tech.needs()
    // The two colours of a synergy count as one, under the name of the one this technology asks for more.
    val synergy = synergyOf(seat).sortedByDescending { needs[it] }
    fun counted(color: TechColor?) = if (color in synergy) synergy.first() else color

    // Psychoarchaeology gives every specialty for good, so that there is nothing to exhaust.
    val psychoarchaeology = setup.ruleset.keepsSpecialties(owned)
    val planets = planetsOf(seat)
    val standing = planets.filter { psychoarchaeology }.flatMap { it.planet.colors() }
    val have = (owned.map { setup.ruleset.technology(it)?.color } + standing).groupingBy(::counted).eachCount()

    var lacking = needs.entries.groupBy({ counted(it.key)!! }, { it.value })
        .mapValues { (color, counts) -> counts.sum() - (have[color] ?: 0) }
        .filterValues { it > 0 }
    val skips = setup.ruleset.skippedPrerequisites(faction(seat), owned, tech)

    // Each specialty pays one prerequisite; take the planet that pays the most until none helps.
    val ready = planets.filterNot { it.exhausted || psychoarchaeology }.map { it.planet }.toMutableList()
    val exhaust = mutableListOf<Planet>()
    fun Planet.paying() = colors().map { counted(it)!! }
    while (lacking.values.sum() > skips) {
        val best = ready.maxByOrNull { pays(it.paying(), lacking) }?.takeIf { pays(it.paying(), lacking) > 0 } ?: break
        ready -= best
        exhaust += best
        lacking = lacking.mapValues { (color, count) -> count - best.paying().count { it == color } }
            .filterValues { it > 0 }
    }
    repeat(skips) {
        val color = lacking.keys.firstOrNull() ?: return@repeat
        lacking = (lacking + (color to lacking.getValue(color) - 1)).filterValues { it > 0 }
    }

    val researches = tech.researchable && setup.ruleset.mayResearch(faction(seat)?.id)
    val now = lacking.isEmpty() && researches
    val inheritance = setup.ruleset.inheritanceCost(owned).takeIf { researches && lacking.isNotEmpty() }
    return ResearchOption(tech, now, if (now) exhaust else emptyList(), lacking, inheritance)
}

/** The colours the seat's breakthrough links; none until the seat has it. */
internal fun GameState.synergyOf(seat: SeatId): List<TechColor> =
    if (hasBreakthrough(seat)) breakthrough(seat)?.synergy.orEmpty().map { it.color() } else emptyList()

private fun Technology.needs(): Map<TechColor, Int> = mapOf(
    TechColor.Blue to prerequisites.blue,
    TechColor.Green to prerequisites.green,
    TechColor.Red to prerequisites.red,
    TechColor.Yellow to prerequisites.yellow,
)

private fun TechSpecialty.color(): TechColor = when (this) {
    TechSpecialty.Blue -> TechColor.Blue
    TechSpecialty.Green -> TechColor.Green
    TechSpecialty.Red -> TechColor.Red
    TechSpecialty.Yellow -> TechColor.Yellow
}

private fun Planet.colors(): List<TechColor> = techSpecialty.map { it.color() }

private fun pays(colors: List<TechColor>, lacking: Map<TechColor, Int>): Int =
    lacking.entries.sumOf { (color, count) -> minOf(count, colors.count { it == color }) }
