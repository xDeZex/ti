package orrery.game.setup

import orrery.game.Seat
import orrery.game.SeatId
import orrery.game.log.GameState

/** Null for a seat this game does not have. */
fun GameState.seat(id: SeatId): Seat? = setup.seats.getOrNull(id.index)

fun GameState.nameOf(id: SeatId): String = seat(id)?.name ?: "Seat ${id.index + 1}"

/** Null for a seat that chose none. */
fun GameState.factionName(id: SeatId): String? = seat(id)?.faction?.let { setup.ruleset.faction(it)?.name }

fun GameState.isEliminated(seat: SeatId): Boolean = seat in setup.eliminated

/** A seat of this game that is not eliminated. */
fun GameState.isPlaying(seat: SeatId): Boolean = seat(seat) != null && !isEliminated(seat)

/** The next seat to the left of [seat] that is still in the game; null when there is no other one. */
fun GameState.nextPlayingAfter(seat: SeatId): SeatId? =
    generateSequence(seat.clockwise(setup.seats.size)) { it.clockwise(setup.seats.size) }
        .take(setup.seats.size - 1)
        .firstOrNull(::isPlaying)

/** The seats still in the game, in table order. */
fun GameState.seatsPlaying(): List<Seat> = setup.seats.filterNot { isEliminated(it.id) }
