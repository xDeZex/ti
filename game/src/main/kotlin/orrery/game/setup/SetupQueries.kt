package orrery.game.setup

import orrery.game.Seat
import orrery.game.SeatId
import orrery.game.log.GameState

/** Null for a seat this game does not have. */
fun GameState.seat(id: SeatId): Seat? = setup.seats.getOrNull(id.index)

fun GameState.nameOf(id: SeatId): String = seat(id)?.name ?: "Seat ${id.index + 1}"
