package orrery.game.setup

import orrery.game.Seat
import orrery.game.SeatId

/** [seat] moved to the place [to], the others closing up; every seat's id is its place afterwards. */
fun List<Seat>.movedTo(seat: SeatId, to: Int): List<Seat> =
    order(size, seat, to).mapIndexed { place, from -> this[from].copy(id = SeatId(place)) }

/** Where this seat of a table of [seats] sits once [moved] went to the place [to]; for a speaker chosen before. */
fun SeatId.afterMove(moved: SeatId, to: Int, seats: Int): SeatId {
    val place = order(seats, moved, to).indexOf(index)
    return if (place < 0) this else SeatId(place)
}

/** The old places in their new order. */
private fun order(seats: Int, moved: SeatId, to: Int): List<Int> {
    val order = MutableList(seats) { it }
    if (moved.index in order.indices) order.add(to.coerceIn(0, seats - 1), order.removeAt(moved.index))
    return order
}

/** The seats of a new game for the group that sat at [this] one: names and colours in order, no factions yet. */
fun List<Seat>.sameGroup(): List<Seat> =
    take(SEAT_COUNTS.last).mapIndexed { index, seat -> Seat(SeatId(index), seat.name, seat.color) }
