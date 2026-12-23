package orrery.game.sheet

import orrery.catalog.PlanetKind
import orrery.game.SeatId
import orrery.game.event.CounterSet
import orrery.game.log.Advice
import orrery.game.log.GameState

private val pools = listOf(Counter.Tactic, Counter.Fleet, Counter.Strategy)

/**
 * The most commodities the seat holds: its faction's number and one more for each space station. Null while no faction
 * is chosen, or where there is no limit.
 */
fun GameState.commodityCap(seat: SeatId): Int? {
    if (setup.ruleset.commoditiesUnlimited) return null
    return faction(seat)?.commodities?.plus(stations(seat))
}

private fun GameState.stations(seat: SeatId): Int = planetsOf(seat).count { it.planet.kind == PlanetKind.SpaceStation }

/** Why the commodities would be too many at [value]; null when they would not. */
fun GameState.commodityAdvice(seat: SeatId, value: Int = count(seat, Counter.Commodities)): Advice? {
    val cap = commodityCap(seat) ?: return null
    if (value <= cap) return null
    val who = if (stations(seat) == 0) "This faction" else "With its space stations this seat"
    return Advice("commodities.overCap", "$who holds at most $cap commodities.")
}

/** The tokens in the three command pools. */
fun GameState.commandTokens(seat: SeatId): Int = pools.sumOf { count(seat, it) }

/** Why [total] command tokens in the pools would be too many; null when they would not. */
fun GameState.commandTokenAdvice(seat: SeatId, total: Int = commandTokens(seat)): Advice? {
    val limit = setup.ruleset.commandTokenLimit
    if (total <= limit) return null
    return Advice("tokens.overLimit", "A player has only $limit command tokens.")
}

/** Only a count going up is worth a word: taking some off is the way back. */
internal fun GameState.adviseCounter(event: CounterSet): List<Advice> {
    val change = event.value - count(event.seat, event.counter)
    if (change <= 0) return emptyList()
    return listOfNotNull(
        when (event.counter) {
            Counter.Commodities -> commodityAdvice(event.seat, event.value)
            in pools -> commandTokenAdvice(event.seat, commandTokens(event.seat) + change)
            else -> null
        },
    )
}
