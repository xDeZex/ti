package orrery.game.round

import orrery.catalog.StrategyCardId
import orrery.game.SeatId
import orrery.game.event.GameEvent
import orrery.game.event.NaaluTokenSet
import orrery.game.event.Passed
import orrery.game.event.PhaseEntered
import orrery.game.event.SecondariesClosed
import orrery.game.event.SecondaryAnswered
import orrery.game.event.SpeakerSet
import orrery.game.event.StatusStepDone
import orrery.game.event.StrategyCardPicked
import orrery.game.event.StrategyCardPlayed
import orrery.game.event.TurnEnded
import orrery.game.log.GameState
import orrery.game.log.keepingTurn
import orrery.game.score.isOver
import orrery.game.setup.seat
import orrery.game.sheet.readyCards
import orrery.game.sheet.readyPlanets

// Every command gives nothing where it makes no sense: on a repeated tap, and once the game is over.

/** The seat whose pick it is takes [card], unless someone has it already. */
fun GameState.pick(card: StrategyCardId): List<GameEvent> =
    listOfNotNull(pickingSeat()?.takeIf { card !in round.picks }?.let { StrategyCardPicked(it, card) })

/** From the strategy phase to the turns, also with cards still to pick or none picked at all. */
fun GameState.startActionPhase(): List<GameEvent> = enter(Phase.Action, round.phase == Phase.Strategy)

/** Ends the turn of [seat], the one the screen showed. Nothing unless it is active, so a repeat ends no other turn. */
fun GameState.endTurn(seat: SeatId? = activeSeat()): List<GameEvent> =
    listOfNotNull(seat?.takeIf { it == activeSeat() }?.let(::TurnEnded))

/** [seat] passes; nothing unless it is active, as for [endTurn]. When it was the last one, the status phase begins. */
fun GameState.pass(seat: SeatId? = activeSeat()): List<GameEvent> = when {
    seat == null || seat != activeSeat() -> emptyList()
    nextSeat() == null -> listOf(Passed(seat), PhaseEntered(Phase.Status))
    else -> listOf(Passed(seat))
}

/** The active seat plays [card], if it holds it unused. */
fun GameState.play(card: StrategyCardId): List<GameEvent> =
    activeSeat()?.takeIf { seat -> unplayedCards(seat).any { it.id == card } }
        ?.let { listOf(StrategyCardPlayed(it, card)) }.orEmpty()

/** [used] is false for a seat that does not follow. */
fun GameState.answerSecondary(seat: SeatId, used: Boolean): List<GameEvent> =
    if (seat in secondariesOwed()) listOf(SecondaryAnswered(seat, used)) else emptyList()

/** "Everyone's done": nobody has to answer any more. */
fun GameState.closeSecondaries(): List<GameEvent> =
    if (isOver() || round.strategicAction == null) emptyList() else listOf(SecondariesClosed)

/** [seat] gets the speaker token, unless it has it. */
fun GameState.giveSpeaker(seat: SeatId): List<GameEvent> =
    if (isOver() || seat(seat) == null || seat == speaker()) emptyList() else listOf(SpeakerSet(seat))

/** [seat] gets the token with initiative 0, unless it has it. */
fun GameState.giveZeroToken(seat: SeatId): List<GameEvent> =
    if (isOver() || seat(seat) == null || seat == zeroToken()) emptyList() else keepingTurn(listOf(NaaluTokenSet(seat)))

/** On from the action phase when everyone has passed by correction. */
fun GameState.startStatusPhase(): List<GameEvent> =
    enter(Phase.Status, round.phase == Phase.Action && activeSeat() == null)

/** Ticks [step] off. [StatusStep.ReadyCards] also readies what the sheets hold exhausted. */
fun GameState.finishStep(step: StatusStep): List<GameEvent> = when {
    step !in stepsToDo() -> emptyList()
    step == StatusStep.ReadyCards -> listOf(StatusStepDone(step)) + readyCards()
    else -> listOf(StatusStepDone(step))
}

/** Out of the status phase, whatever is still to do there. Cards not readied yet are readied on the way. */
fun GameState.finishStatus(next: Phase = phaseAfterStatus()): List<GameEvent> {
    val leave = enter(next, round.phase == Phase.Status)
    return if (leave.isNotEmpty() && StatusStep.ReadyCards in stepsToDo()) leave + readyCards() else leave
}

/**
 * On to the next round. Nothing in a strategy phase or while a seat is active, so a repeat skips no round. Leaving the
 * agenda phase readies the planets.
 */
fun GameState.nextRound(): List<GameEvent> {
    val leave = enter(Phase.Strategy, round.phase != Phase.Strategy && activeSeat() == null)
    return if (leave.isNotEmpty() && round.phase == Phase.Agenda) leave + readyPlanets() else leave
}

private fun GameState.enter(phase: Phase, allowed: Boolean): List<GameEvent> =
    if (allowed && !isOver()) listOf(PhaseEntered(phase)) else emptyList()
