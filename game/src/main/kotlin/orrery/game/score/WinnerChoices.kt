package orrery.game.score

import orrery.game.SeatId
import orrery.game.log.GameState

/** Who the table can declare the winner; [deckSpent] where that is only because no card is left to reveal. */
data class WinnerChoices(val seats: List<SeatId>, val deckSpent: Boolean)

/** Nobody once a winner is declared, or while no end of the game has come. */
fun GameState.winnerChoices(): WinnerChoices {
    // Several where they are level on points: the table may not keep the sheets the tie break is read from.
    val contenders = levelAtEnd().map { it.seat }.ifEmpty { listOfNotNull(contender()) }
    val spent = !isOver() && contenders.isEmpty() && deckSpent()
    return WinnerChoices(if (spent) listOf(leader()) else contenders, spent)
}
