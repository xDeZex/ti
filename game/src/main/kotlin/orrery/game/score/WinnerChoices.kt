package orrery.game.score

import orrery.game.SeatId
import orrery.game.log.GameState
import orrery.game.round.Phase
import orrery.game.round.StatusStep

/** Who the table can declare the winner; [deckSpent] where that is only because no card is left to reveal. */
data class WinnerChoices(val seats: List<SeatId>, val deckSpent: Boolean)

/** Nobody once a winner is declared, or while no end of the game has come. */
fun GameState.winnerChoices(): WinnerChoices {
    // Several where they are level on points: the table may not keep the sheets the tie break is read from.
    val contenders = levelAtEnd().map { it.seat }.ifEmpty { listOfNotNull(contender()) }
    val spent = !isOver() && contenders.isEmpty() && deckSpent() && revealDue()
    return WinnerChoices(if (spent) listOf(leader()) else contenders, spent)
}

/** A deck of ten, two of them up from setup, has none left for the status phase of this round. */
private const val LAST_ROUND = 9

/**
 * The game ends when a card is to be turned up and there is none, not when the last one is: in a status phase once the
 * scoring is done and while its reveal is not. It stays due through the agenda phase where the step was left out, and
 * once the last round the deck can fill is over.
 */
private fun GameState.revealDue(): Boolean = round.number > LAST_ROUND || when (round.phase) {
    Phase.Status -> StatusStep.ScoreObjectives in round.stepsDone && StatusStep.RevealObjective !in round.stepsDone
    Phase.Agenda -> StatusStep.RevealObjective !in round.stepsDone
    Phase.Strategy, Phase.Action -> false
}
