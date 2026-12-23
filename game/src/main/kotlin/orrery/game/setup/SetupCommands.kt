package orrery.game.setup

import orrery.catalog.RulesetConfig
import orrery.game.PlayerColor
import orrery.game.Seat
import orrery.game.SeatId
import orrery.game.event.GameCreated
import orrery.game.event.GameEvent

val SEAT_COUNTS = 3..8

/** [count] seats with a name and a colour of their own, to be edited. */
fun defaultSeats(count: Int): List<Seat> = PlayerColor.entries.take(count).mapIndexed { index, color ->
    Seat(SeatId(index), "Player ${index + 1}", color)
}

/** Gives [seat] the colour [color]; a seat that had it takes the old one in exchange. */
fun List<Seat>.recolored(seat: SeatId, color: PlayerColor): List<Seat> {
    val old = find { it.id == seat }?.color ?: return this
    return map {
        when {
            it.id == seat -> it.copy(color = color)
            it.color == color -> it.copy(color = old)
            else -> it
        }
    }
}

/** The first act of a game, which then waits for the first strategy card to be picked. */
fun createGame(seats: List<Seat>, ruleset: RulesetConfig, speaker: SeatId = SeatId(0)): List<GameEvent> =
    listOf(GameCreated(seats, ruleset, speaker))
