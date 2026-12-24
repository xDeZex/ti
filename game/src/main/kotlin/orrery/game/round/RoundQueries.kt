package orrery.game.round

import orrery.catalog.StrategyCard
import orrery.game.Seat
import orrery.game.SeatId
import orrery.game.log.GameState
import orrery.game.score.custodiansTaken
import orrery.game.score.isOver
import orrery.game.setup.SEAT_COUNTS
import orrery.game.setup.isEliminated
import orrery.game.setup.seat

/** The seat that holds the speaker token. */
fun GameState.speaker(): SeatId = round.speaker ?: setup.firstSpeaker

/** The seat that holds the token with initiative 0. Null when nobody does, and when its holder is eliminated. */
fun GameState.zeroToken(): SeatId? = (round.zeroToken ?: zeroTokenOwner())?.takeUnless(::isEliminated)

/** The seat whose faction owns that token. */
internal fun GameState.zeroTokenOwner(): SeatId? = setup.seats.find { it.faction == setup.ruleset.zeroTokenFaction }?.id

/** The strategy cards [seat] took this round, by initiative. */
fun GameState.cardsOf(seat: SeatId): List<StrategyCard> =
    round.picks.filterValues { it == seat }.keys.mapNotNull(setup.ruleset::strategyCard).sortedBy { it.initiative }

/** The seats that still pick a strategy card, one entry per card: clockwise from the speaker, once or twice around. */
fun GameState.picksToCome(): List<SeatId> {
    if (isOver() || round.phase != Phase.Strategy || setup.seats.size !in SEAT_COUNTS) return emptyList()
    return (1..setup.ruleset.picksPerSeat(setup.seats.size)).flatMap { lap ->
        clockwiseFrom(speaker()).filter { !isEliminated(it) && cardsOf(it).size < lap }
    }
}

/** Whose pick it is. Null outside the strategy phase and once everyone has their cards. */
fun GameState.pickingSeat(): SeatId? = picksToCome().firstOrNull()

/** The strategy cards [seat] still has to play before it may pass. */
fun GameState.unplayedCards(seat: SeatId): List<StrategyCard> = cardsOf(seat).filter { it.id !in round.played }

/** What decides when the seat's turn comes: the 0 token, or else its lowest card. Null while no cards are held. */
fun GameState.initiative(seat: SeatId): Int? = when {
    round.picks.isEmpty() -> null
    seat == zeroToken() -> 0
    else -> cardsOf(seat).firstOrNull()?.initiative
}

/**
 * The seats still playing in the order turns and status steps are taken: by initiative. Seats without one come last,
 * clockwise from the speaker, and so does everyone while no cards are held. Voting and secondaries have orders of their
 * own.
 */
fun GameState.initiativeOrder(): List<SeatId> = turnOrder().filterNot(::isEliminated)

/** Every seat of the game as a list shows them: in [initiativeOrder], then the eliminated ones. */
fun GameState.seatsInOrder(): List<Seat> =
    initiativeOrder().mapNotNull(::seat) + setup.seats.filter { isEliminated(it.id) }

/** Every seat by initiative, the eliminated ones too: the turn may have stood at one of them. */
internal fun GameState.turnOrder(): List<SeatId> = clockwiseFrom(speaker()).sortedBy { initiative(it) ?: Int.MAX_VALUE }

/** The [turnOrder] in [phase] of round [number]: how it ended, or while it lasts, how it is now. */
internal fun GameState.turnOrder(number: Int, phase: Phase): List<SeatId> =
    round.orders[PhaseOfRound(number, phase)].takeIf { number != round.number || phase != round.phase }
        ?: turnOrder()

/** Every seat once, [first] first. */
private fun GameState.clockwiseFrom(first: SeatId): List<SeatId> =
    generateSequence(first) { it.clockwise(setup.seats.size) }.take(setup.seats.size).toList()

/** Whose turn it is. Null outside the action phase, once everyone has passed and once the game is over. */
fun GameState.activeSeat(): SeatId? = when {
    isOver() || round.phase != Phase.Action -> null
    round.turn != null && !isEliminated(round.turn) -> round.turn
    else -> following(round.lastTurn).firstOrNull()
}

/** One turn of the game, to tell it from the next one, also where the same seat has that too. */
data class TurnId(val round: Int, val ended: Int)

/** The turn that is on, or comes next. */
fun GameState.turnId(): TurnId = TurnId(round.number, round.turnsEnded)

/** A turn of this round has ended or a card has been played in it, so whoever has the turn keeps it. */
fun GameState.turnsBegun(): Boolean = round.turnsEnded > 0 || round.playedThisTurn

/** Who comes after the active seat. Null when that is nobody else. */
fun GameState.nextSeat(): SeatId? = activeSeat()?.let { active -> following(active).firstOrNull { it != active } }

/** Who may follow the strategy card being played: everyone else, clockwise, whether they have passed or not. */
fun GameState.followers(): List<SeatId> =
    round.strategicAction?.let { action -> clockwiseFrom(action.seat).drop(1).filterNot(::isEliminated) }.orEmpty()

/** The followers who have not answered yet. */
fun GameState.secondariesOwed(): List<SeatId> = round.strategicAction?.takeIf {
    !isOver()
}?.let { action -> followers().filter { it !in action.answers } }.orEmpty()

/** The card being played moves the speaker token, and nobody has said where to. */
fun GameState.speakerOwed(): Boolean = round.strategicAction?.let { action ->
    !action.speakerGiven && setup.ruleset.strategyCard(action.card)?.movesSpeaker == true
} ?: false

/** What is left of the status phase, in its order. */
fun GameState.stepsToDo(): List<StatusStep> =
    if (round.phase == Phase.Status && !isOver()) StatusStep.entries.filter { it !in round.stepsDone } else emptyList()

/** The agenda phase once the custodians are gone, until then the next round. */
fun GameState.phaseAfterStatus(): Phase = if (custodiansTaken()) Phase.Agenda else Phase.Strategy

/** The seats still in the round, starting after [seat] and ending with it. */
private fun GameState.following(seat: SeatId?): List<SeatId> {
    val order = turnOrder()
    val start = if (seat == null) 0 else order.indexOf(seat) + 1
    return (order.drop(start) + order.take(start)).filter { it !in round.passed && !isEliminated(it) }
}
