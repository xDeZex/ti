package orrery.game.setup

import kotlin.random.Random
import kotlin.random.nextInt
import orrery.catalog.FactionId
import orrery.catalog.Ruleset
import orrery.game.Seat
import orrery.game.SeatId

/** [seat] gets a random faction, another than it has, that goes with the others'; unchanged when none is left. */
fun List<Seat>.randomFaction(seat: SeatId, ruleset: Ruleset, random: Random): List<Seat> {
    val current = find { it.id == seat } ?: return this
    val taken = filter { it.id != seat }.mapNotNull { it.faction }.toSet()
    val drawn = ruleset.draw(taken, random, except = current.faction) ?: return this
    return map { if (it.id == seat) it.copy(faction = drawn) else it }
}

/** Every seat without a faction gets a random one, as long as there are any left. */
fun List<Seat>.randomFactions(ruleset: Ruleset, random: Random): List<Seat> {
    val taken = mapNotNull { it.faction }.toMutableSet()
    return map { seat ->
        val drawn = if (seat.faction == null) ruleset.draw(taken, random) else null
        if (drawn == null) seat else seat.copy(faction = drawn).also { taken += drawn }
    }
}

/**
 * "Pick from N": up to [perSeat] factions for each seat without one. Any one pick per seat makes a table the ruleset
 * allows, so no faction is offered twice. When they run short they are dealt round the table until none is left.
 */
fun List<Seat>.factionOffers(perSeat: Int, ruleset: Ruleset, random: Random): Map<SeatId, List<FactionId>> {
    val taken = mapNotNull { it.faction }.toMutableSet()
    val offers = filter { it.faction == null }.associate { it.id to mutableListOf<FactionId>() }
    repeat(perSeat) {
        offers.values.forEach { offer ->
            ruleset.draw(taken, random)?.let {
                offer += it
                taken += it
            }
        }
    }
    return offers
}

/** One of [seats] places. */
fun randomSpeaker(seats: Int, random: Random): SeatId = SeatId(random.nextInt(0 until seats))

/** The setup variants of one faction share one chance in the draw. */
private fun Ruleset.draw(taken: Set<FactionId>, random: Random, except: FactionId? = null): FactionId? = factions(taken)
    .filter { it.id != except }
    .groupBy { it.variantOf ?: it.id }
    .values
    .randomOrNull(random)
    ?.random(random)
    ?.id
