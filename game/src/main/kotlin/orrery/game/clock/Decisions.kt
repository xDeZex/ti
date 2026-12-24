package orrery.game.clock

import orrery.game.SeatId
import orrery.game.agenda.leading
import orrery.game.agenda.voter
import orrery.game.log.GameState
import orrery.game.round.Phase
import orrery.game.round.StatusStep
import orrery.game.round.activeSeat
import orrery.game.round.cardsOf
import orrery.game.round.pickingSeat
import orrery.game.round.secondariesOwed
import orrery.game.round.speaker
import orrery.game.round.speakerOwed
import orrery.game.round.stepsToDo
import orrery.game.score.isOver

enum class DecisionKind {
    Turn,
    Pick,
    Secondary,
    Vote,

    /** The speaker's choice between outcomes with as many votes. */
    Tie,

    /** What everyone does at the same time: scoring, and later the tokens and cards. */
    Status,

    /** On an agenda until its first vote is recorded: the table talks. */
    Talk,
}

/**
 * One thing to be decided, with an allowance of its own. [seat] is null where the whole table decides. [number] tells
 * those of a kind in one round apart.
 */
data class Decision(val kind: DecisionKind, val seat: SeatId?, val round: Int, val number: Int)

/**
 * What the game waits for, at most one thing at a time. While others follow a strategy card, which they do as one, the
 * turn it was played in stands still, but naming the new speaker is still part of it. A vote recorded says who is next,
 * so before the first one nobody is on a clock of their own.
 */
internal fun GameState.deciding(): Decision? {
    if (setup.seats.isEmpty() || isOver()) return null

    fun by(kind: DecisionKind, seat: SeatId?, number: Int) = Decision(kind, seat, round.number, number)
    return when (round.phase) {
        Phase.Strategy -> pickingSeat()?.let { by(DecisionKind.Pick, it, cardsOf(it).size) }

        Phase.Action -> if (round.strategicAction != null && !speakerOwed()) {
            // Counts every play of the round, also one taken back, so that no later card gets that one's time.
            by(DecisionKind.Secondary, null, round.played.size + round.unplayed).takeIf {
                secondariesOwed().isNotEmpty()
            }
        } else {
            activeSeat()?.let { by(DecisionKind.Turn, it, round.turnsEnded) }
        }

        // Turning a card up is nothing to decide, and what comes after it is done side by side.
        Phase.Status -> stepsToDo().firstOrNull()?.takeIf { it != StatusStep.RevealObjective }
            ?.let { by(DecisionKind.Status, null, minOf(it, StatusStep.DrawActionCards).ordinal) }

        Phase.Agenda -> {
            val open = agenda.open
            val number = agenda.resolved.size
            val voter = voter()
            when {
                open == null -> null
                voter != null && open.votes.isEmpty() -> by(DecisionKind.Talk, null, number)
                voter != null -> by(DecisionKind.Vote, voter, number)
                leading().size != 1 -> by(DecisionKind.Tie, speaker(), number)
                else -> null
            }
        }
    }
}
