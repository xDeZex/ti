package orrery.game.sheet

import orrery.catalog.Planet
import orrery.catalog.PlanetId
import orrery.game.SeatId
import orrery.game.event.GameEvent
import orrery.game.event.PlanetExhaustedSet
import orrery.game.event.PlanetGained
import orrery.game.event.PlanetLost
import orrery.game.log.GameState
import orrery.game.setup.isPlaying

fun GameState.planetName(id: PlanetId): String = setup.ruleset.planet(id)?.name ?: id.value

/** A planet of a seat; an exhausted one cannot be spent until it is readied. */
data class HeldPlanet(val planet: Planet, val exhausted: Boolean)

/** What planets are worth together. */
data class PlanetValues(val resources: Int, val influence: Int)

/** Who has [planet]: the seat that took it, else the seat whose home it is and has not lost it. */
fun GameState.holderOf(planet: PlanetId): SeatId? = sheets.sheets.entries.find { planet in it.value.planets }?.key
    ?: setup.seats.find {
        planet in faction(it.id)?.homePlanets.orEmpty() && planet !in sheet(it.id).planetsLost
    }?.id

/** The seat's home planets, then those taken, in the order taken. A home planet starts ready. */
fun GameState.planetsOf(seat: SeatId): List<HeldPlanet> {
    val taken = sheet(seat).planets
    return (faction(seat)?.homePlanets.orEmpty() + taken.keys)
        .distinct()
        .filter { holderOf(it) == seat }
        .mapNotNull { id -> setup.ruleset.planet(id)?.let { HeldPlanet(it, taken[id] ?: false) } }
}

/** The totals of the seat's planets, or only of the ready ones. */
fun GameState.planetValues(seat: SeatId, readyOnly: Boolean = false): PlanetValues {
    val counted = planetsOf(seat).filterNot { readyOnly && it.exhausted }
    return PlanetValues(counted.sumOf { it.planet.resources }, counted.sumOf { it.planet.influence })
}

/** The planets of this game whose name holds [query], those beginning with it first; none for an empty query. */
fun GameState.searchPlanets(query: String): List<Planet> {
    val wanted = query.plain()
    if (wanted.isEmpty()) return emptyList()
    return setup.ruleset.planets()
        .filter { wanted in it.name.plain() }
        .sortedWith(compareBy({ !it.name.plain().startsWith(wanted) }, { it.name }))
}

/** Without case, spaces and apostrophes, which nobody types at the table. */
private fun String.plain() = filter { it.isLetterOrDigit() }.lowercase()

/**
 * Takes the planet [from] whoever the screen showed it with, and it arrives exhausted; nothing when the seat has it
 * already, or somebody else has it by now.
 */
fun GameState.gainPlanet(seat: SeatId, planet: PlanetId, from: SeatId? = holderOf(planet)): List<GameEvent> {
    val holder = holderOf(planet)
    if (holder != from || holder == seat || !isPlaying(seat)) return emptyList()
    return planetMoved(planet, holder, seat) + pointGained(seat, setup.ruleset.planet(planet)?.vpSourceId)
}

/** [planet] alone goes to [to] and arrives exhausted. */
internal fun planetMoved(planet: PlanetId, from: SeatId?, to: SeatId): List<GameEvent> = listOfNotNull(
    // The loss is said too: without it a home planet would go back home once the taker loses it.
    from?.let { PlanetLost(it, planet) },
    PlanetGained(to, planet),
    // Exhausting is its own event, so that a PlanetGained in a saved game keeps meaning what it did.
    PlanetExhaustedSet(to, planet, true),
)

fun GameState.losePlanet(seat: SeatId, planet: PlanetId): List<GameEvent> = if (holderOf(planet) == seat) {
    listOf(PlanetLost(seat, planet)) + pointLost(seat, setup.ruleset.planet(planet)?.vpSourceId)
} else {
    emptyList()
}

/** Exhausts or readies a planet of the seat; nothing when it is so already. */
fun GameState.setPlanetExhausted(seat: SeatId, planet: PlanetId, exhausted: Boolean): List<GameEvent> {
    val held = planetsOf(seat).find { it.planet.id == planet } ?: return emptyList()
    if (held.exhausted == exhausted || !isPlaying(seat)) return emptyList()
    return listOf(PlanetExhaustedSet(seat, planet, exhausted))
}
