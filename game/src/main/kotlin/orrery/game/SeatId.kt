package orrery.game

import kotlinx.serialization.Serializable

/** A place at the table, numbered clockwise from 0. */
@Serializable
@JvmInline
value class SeatId(val index: Int) {
    fun clockwise(seats: Int): SeatId = SeatId((index + 1) % seats)
}
