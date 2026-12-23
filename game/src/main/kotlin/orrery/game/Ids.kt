package orrery.game

import kotlinx.serialization.Serializable

/** Names the game's file. */
@Serializable
@JvmInline
value class GameId(val value: String)

/** A place at the table, numbered clockwise from 0. */
@Serializable
@JvmInline
value class SeatId(val index: Int) {
    fun clockwise(seats: Int): SeatId = SeatId((index + 1) % seats)
}

/** An entry of the VP ledger, numbered from 1 within its game. */
@Serializable
@JvmInline
value class GrantId(val number: Int)
