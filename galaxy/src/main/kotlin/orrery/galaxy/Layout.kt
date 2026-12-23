package orrery.galaxy

import orrery.catalog.MapLayout

/** The board positions of the home places, seat 1 first, as indices of the map string. */
internal val MapLayout.homes: List<Int> get() = seats.sortedBy { it.seat }.map { it.homeMapIndex }

/** For each seat, seat 1 first, the board positions of its slice in [MapLayout.sliceOrder]. */
internal val MapLayout.slicePlaces: List<List<Int>>
    get() {
        val index = positions.associate { it.id to it.mapIndex }
        return seats.sortedBy { it.seat }.map { seat ->
            sliceOrder.map { index.getValue(seat.slice.getValue(it)) }
        }
    }
