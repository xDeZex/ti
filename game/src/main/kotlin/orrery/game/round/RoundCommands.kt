package orrery.game.round

import orrery.game.SeatId
import orrery.game.event.GameEvent
import orrery.game.event.Passed
import orrery.game.event.PhaseEntered
import orrery.game.event.TurnEnded
import orrery.game.log.GameState
import orrery.game.score.isOver

/** Ends the turn of [seat], the one the screen showed. Nothing unless it is active, so a repeat ends no other turn. */
fun GameState.endTurn(seat: SeatId? = activeSeat()): List<GameEvent> =
    listOfNotNull(seat?.takeIf { it == activeSeat() }?.let(::TurnEnded))

/** [seat] passes; nothing unless it is active, as for [endTurn]. */
fun GameState.pass(seat: SeatId? = activeSeat()): List<GameEvent> =
    listOfNotNull(seat?.takeIf { it == activeSeat() }?.let(::Passed))

/**
 * On to the next round, straight into its action phase until there are strategy cards to pick. Nothing in a strategy
 * phase or while a seat is active, so a repeat skips no round, and nothing once the game is over.
 */
fun GameState.nextRound(): List<GameEvent> = if (isOver() || round.phase == Phase.Strategy || activeSeat() != null) {
    emptyList()
} else {
    listOf(PhaseEntered(Phase.Strategy), PhaseEntered(Phase.Action))
}
