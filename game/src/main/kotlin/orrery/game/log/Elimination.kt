package orrery.game.log

import orrery.game.SeatId
import orrery.game.event.ActiveSeatSet
import orrery.game.event.EliminatedSet
import orrery.game.event.GameEvent
import orrery.game.event.SecondariesClosed
import orrery.game.event.SpeakerSet
import orrery.game.event.TurnKept
import orrery.game.round.activeSeat
import orrery.game.round.nextSeat
import orrery.game.round.secondariesOwed
import orrery.game.round.speaker
import orrery.game.round.speakerOwed
import orrery.game.score.isOver
import orrery.game.setup.isEliminated
import orrery.game.setup.nextPlayingAfter
import orrery.game.setup.seat

/**
 * Marks [seat] as eliminated, or takes the mark back, together with what has to follow in the same act: the speaker
 * token and the turn move on from a seat that leaves, and no strategy card is left waiting for it. Taking the mark back
 * gives neither of them back; that is what undo is for.
 */
fun GameState.setEliminated(seat: SeatId, eliminated: Boolean): List<GameEvent> {
    if (isOver() || seat(seat) == null || isEliminated(seat) == eliminated) return emptyList()
    val set = EliminatedSet(seat, eliminated)
    return if (eliminated) leaving(set) else returning(set)
}

private fun GameState.leaving(set: EliminatedSet): List<GameEvent> = buildList {
    add(set)
    val left = this@leaving + Act(0, listOf(set))
    if (speaker() == set.seat) {
        left.nextPlayingAfter(set.seat)?.let { add(SpeakerSet(it)) }
    }
    val next = nextSeat().takeIf { activeSeat() == set.seat }
    val action = round.strategicAction
    if (next != null) {
        add(ActiveSeatSet(next))
    } else if (action != null) {
        val after = this@leaving + Act(0, toList())
        if (action.seat == set.seat || (after.secondariesOwed().isEmpty() && !after.speakerOwed())) {
            add(SecondariesClosed)
        }
    }
}

/** A seat that comes back between the last turn and this one must not take the turn over. */
private fun GameState.returning(set: EliminatedSet): List<GameEvent> {
    val active = activeSeat()
    val moved = active != null && (this + Act(0, listOf(set))).activeSeat() != active
    return if (moved) listOf(set, TurnKept(active)) else listOf(set)
}
