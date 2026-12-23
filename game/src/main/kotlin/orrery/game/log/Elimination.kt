package orrery.game.log

import orrery.game.SeatId
import orrery.game.event.ActiveSeatSet
import orrery.game.event.EliminatedSet
import orrery.game.event.GameEvent
import orrery.game.event.SecondariesClosed
import orrery.game.event.SpeakerSet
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
    return if (eliminated) leaving(set) else keepingTurn(listOf(set))
}

private fun GameState.leaving(set: EliminatedSet): List<GameEvent> {
    val onTurn = activeSeat() == set.seat
    val events = buildList {
        add(set)
        val left = after(listOf(set))
        if (speaker() == set.seat) {
            left.nextPlayingAfter(set.seat)?.let { add(SpeakerSet(it)) }
        }
        val next = nextSeat().takeIf { onTurn }
        val action = round.strategicAction
        if (next != null) {
            add(ActiveSeatSet(next))
        } else if (action != null) {
            val after = after(toList())
            if (action.seat == set.seat || (after.secondariesOwed().isEmpty() && !after.speakerOwed())) {
                add(SecondariesClosed)
            }
        }
    }
    return if (onTurn) events else keepingTurn(events)
}
