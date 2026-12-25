package orrery.game.log

import orrery.game.SeatId
import orrery.game.event.ActiveSeatSet
import orrery.game.event.GameEvent
import orrery.game.event.PassedSet
import orrery.game.event.PhaseEntered
import orrery.game.event.TurnKept
import orrery.game.round.Phase
import orrery.game.round.TurnId
import orrery.game.round.activeSeat
import orrery.game.round.turnId
import orrery.game.score.isOver
import orrery.game.setup.isPlaying
import orrery.game.setup.seatsPlaying

// Corrections of whose turn it is. Like every command they give nothing where they would change nothing.

/**
 * It is [seat]'s turn, in the action phase and unless it has passed. The turn starts afresh, so a strategy card still
 * being followed is closed. Nothing once it is no longer the [turn] of [from], both as the screen
 * showed them.
 */
fun GameState.setActiveSeat(seat: SeatId, from: SeatId? = activeSeat(), turn: TurnId = turnId()): List<GameEvent> =
    if (from == activeSeat() && turn == turnId() && turnsCorrectable(seat) && seat !in round.passed && seat != from) {
        listOf(ActiveSeatSet(seat))
    } else {
        emptyList()
    }

/**
 * [seat] has passed, or is back in the round; in the action phase. A seat put back in leaves the turn where it is.
 * Where the turn moves on from one in which a strategy card was played, also to a seat put back in after everyone has
 * passed, the next turn starts afresh, as after [setActiveSeat].
 */
fun GameState.setPassed(seat: SeatId, passed: Boolean): List<GameEvent> {
    if (!turnsCorrectable(seat) || (seat in round.passed) == passed) return emptyList()
    val set = PassedSet(seat, passed)
    return if (passed) movingTurn(set) else puttingBack(set)
}

/**
 * [seat] comes back after the last pass: the action phase again, in which everyone else has passed. Played strategy
 * cards stay played, and its next pass leads to the status phase again. Nothing once something has been done or scored
 * there.
 */
fun GameState.returnToRound(seat: SeatId): List<GameEvent> {
    if (isOver() || round.phase != Phase.Status || statusTouched() || !isPlaying(seat)) return emptyList()
    val others = seatsPlaying().filter { it.id != seat }.map { PassedSet(it.id, true) }
    // Where everyone passed by correction, the turn the card was played in was never ended.
    val freshTurn = listOfNotNull(ActiveSeatSet(seat).takeIf { round.playedThisTurn })
    return listOf(PhaseEntered(Phase.Action)) + others + freshTurn
}

/** Whether a step was ticked off or something scored in this round's status phase. */
fun GameState.statusTouched(): Boolean =
    round.stepsDone.isNotEmpty() || score.grants.any { it.round == round.number && it.phase == Phase.Status }

/** [events], which are not about turns, without the turn moving: it stays where it is even if the order changes. */
internal fun GameState.keepingTurn(events: List<GameEvent>): List<GameEvent> {
    val active = activeSeat() ?: return events
    return if (after(events).activeSeat() == active) events else events + TurnKept(active)
}

/** [set], which puts a seat back in the round: the turn stays with who has it, and if nobody does it moves there. */
internal fun GameState.puttingBack(set: GameEvent): List<GameEvent> =
    if (activeSeat() != null) keepingTurn(listOf(set)) else movingTurn(set)

/** [set], and a fresh turn where it moves the turn on from one in which a strategy card was played. */
private fun GameState.movingTurn(set: GameEvent): List<GameEvent> {
    // With everyone out, the last card played tells whose turn it was; that seat comes back to it as it left it.
    val hadTurn = activeSeat() ?: round.played.lastOrNull()?.let(round.picks::get)
    val next = after(listOf(set)).activeSeat()
    val freshTurn = next?.takeIf { round.playedThisTurn && it != hadTurn }?.let(::ActiveSeatSet)
    return listOfNotNull(set, freshTurn)
}

private fun GameState.turnsCorrectable(seat: SeatId) = !isOver() && round.phase == Phase.Action && isPlaying(seat)
