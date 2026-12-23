package orrery.game.sheet

import orrery.catalog.FactionId
import orrery.catalog.Planet
import orrery.catalog.TechColor
import orrery.catalog.TechSpecialty
import orrery.catalog.Technology
import orrery.game.SeatId
import orrery.game.event.TechGained
import orrery.game.log.Advice
import orrery.game.log.GameState

private val Nekro = FactionId("nekro")

/**
 * One technology a seat does not own.
 *
 * @property now the seat can research it as things stand
 * @property exhaust the planets whose specialties it would have to exhaust for that
 * @property missing how many technologies of each colour it lacks even with every ready specialty
 */
data class ResearchOption(
    val tech: Technology,
    val now: Boolean,
    val exhaust: List<Planet>,
    val missing: Map<TechColor, Int>,
)

/**
 * What the seat does not own yet: first what it can research without exhausting a planet, then with, then the
 * rest; within each by colour.
 */
fun GameState.researchOptions(seat: SeatId): List<ResearchOption> {
    val owned = ownedTechs(seat).toSet()
    return technologiesFor(seat)
        .filter { it.researchable && it.id !in owned }
        .map { researchOption(seat, it) }
        .sortedWith(
            compareBy<ResearchOption>({ !it.now }, { it.exhaust.isNotEmpty() }, { it.tech.color })
                .thenBy { it.missing.values.sum() }
                .thenBy { it.tech.name },
        )
}

internal fun GameState.adviseTech(event: TechGained): List<Advice> {
    if (faction(event.seat)?.id == Nekro) {
        return listOf(Advice("nekro", "Nekro cannot research, so add this only if something else gave it."))
    }
    val tech = setup.ruleset.technology(event.tech) ?: return emptyList()
    val missing = researchOption(event.seat, tech).missing
    if (missing.isEmpty()) return emptyList()
    val lacking = missing.entries.joinToString(" and ") { (color, count) -> "$count ${color.name.lowercase()}" }
    return listOf(Advice("prerequisites", "${tech.name} still lacks $lacking among its prerequisites."))
}

private fun GameState.researchOption(seat: SeatId, tech: Technology): ResearchOption {
    val owned = ownedTechs(seat).groupingBy { setup.ruleset.technology(it)?.color }.eachCount()
    var lacking = tech.needs().mapValues { (color, count) -> count - (owned[color] ?: 0) }.filterValues { it > 0 }

    // Each specialty pays one prerequisite; take the planet that pays the most until none helps.
    val ready = planetsOf(seat).filterNot { it.exhausted }.map { it.planet }.toMutableList()
    val exhaust = mutableListOf<Planet>()
    while (lacking.isNotEmpty()) {
        val best = ready.maxByOrNull { it.pays(lacking) }?.takeIf { it.pays(lacking) > 0 } ?: break
        ready -= best
        exhaust += best
        lacking = lacking.mapValues { (color, count) -> count - best.colors().count { it == color } }
            .filterValues { it > 0 }
    }

    val now = lacking.isEmpty() && faction(seat)?.id != Nekro
    return ResearchOption(tech, now, if (now) exhaust else emptyList(), lacking)
}

private fun Technology.needs(): Map<TechColor, Int> = mapOf(
    TechColor.Blue to prerequisites.blue,
    TechColor.Green to prerequisites.green,
    TechColor.Red to prerequisites.red,
    TechColor.Yellow to prerequisites.yellow,
)

private fun Planet.colors(): List<TechColor> = techSpecialty.map {
    when (it) {
        TechSpecialty.Blue -> TechColor.Blue
        TechSpecialty.Green -> TechColor.Green
        TechSpecialty.Red -> TechColor.Red
        TechSpecialty.Yellow -> TechColor.Yellow
    }
}

private fun Planet.pays(lacking: Map<TechColor, Int>): Int {
    val colors = colors()
    return lacking.entries.sumOf { (color, count) -> minOf(count, colors.count { it == color }) }
}
