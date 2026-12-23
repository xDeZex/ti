package orrery.game.setup

import orrery.catalog.RulesetConfig
import orrery.game.PlayerColor
import orrery.game.Seat
import orrery.game.SeatId
import orrery.game.event.GameCreated
import orrery.game.event.GameEvent
import orrery.game.event.PhaseEntered
import orrery.game.round.Phase

val SEAT_COUNTS = 3..8

/** [count] seats with a name and a colour of their own, to be edited. */
fun defaultSeats(count: Int): List<Seat> = PlayerColor.entries.take(count).mapIndexed { index, color ->
    Seat(SeatId(index), "Player ${index + 1}", color)
}

/** The first act of a game. Until there is a strategy phase to play, it starts with the action phase. */
fun createGame(seats: List<Seat>, ruleset: RulesetConfig, speaker: SeatId = SeatId(0)): List<GameEvent> =
    listOf(GameCreated(seats, ruleset, speaker), PhaseEntered(Phase.Action))
