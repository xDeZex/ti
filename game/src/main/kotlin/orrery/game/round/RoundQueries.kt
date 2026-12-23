package orrery.game.round

import orrery.catalog.StrategyCard
import orrery.game.SeatId
import orrery.game.log.GameState
import orrery.game.score.VpSource
import orrery.game.score.isOver
import orrery.game.setup.SEAT_COUNTS

/** The seat that holds the speaker token. */
fun GameState.speaker(): SeatId = round.speaker ?: setup.firstSpeaker

/** The seat that holds the token with initiative 0. Null when nobody does. */
fun GameState.zeroToken(): SeatId? = round.zeroToken ?: zeroTokenOwner()

/** The seat whose faction owns that token. */
internal fun GameState.zeroTokenOwner(): SeatId? = setup.seats.find { it.faction == setup.ruleset.zeroTokenFaction }?.id

/** The strategy cards [seat] took this round, by initiative. */
fun GameState.cardsOf(seat: SeatId): List<StrategyCard> =
    round.picks.filterValues { it == seat }.keys.mapNotNull(setup.ruleset::strategyCard).sortedBy { it.initiative }

/** The seats that still pick a strategy card, one entry per card: clockwise from the speaker, once or twice around. */
fun GameState.picksToCome(): List<SeatId> {
    if (isOver() || round.phase != Phase.Strategy || setup.seats.size !in SEAT_COUNTS) return emptyList()
    return (1..setup.ruleset.picksPerSeat(setup.seats.size)).flatMap { lap ->
        clockwiseFrom(speaker()).filter { cardsOf(it).size < lap }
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
 * Every seat in the order turns and status steps are taken: by initiative. Seats without one come last, clockwise from
 * the speaker, and so does everyone while no cards are held. Voting and secondaries have orders of their own.
 */
fun GameState.initiativeOrder(): List<SeatId> = clockwiseFrom(speaker()).sortedBy { initiative(it) ?: Int.MAX_VALUE }

/** Every seat once, [first] first. */
private fun GameState.clockwiseFrom(first: SeatId): List<SeatId> =
    generateSequence(first) { it.clockwise(setup.seats.size) }.take(setup.seats.size).toList()

/** Whose turn it is. Null outside the action phase, once everyone has passed and once the game is over. */
fun GameState.activeSeat(): SeatId? = when {
    isOver() || round.phase != Phase.Action -> null
    round.turn != null -> round.turn
    else -> following(round.lastTurn).firstOrNull()
}

/** Who comes after the active seat. Null when that is nobody else. */
fun GameState.nextSeat(): SeatId? = activeSeat()?.let { active -> following(active).firstOrNull { it != active } }

/** Who may follow the strategy card being played: everyone else, clockwise, whether they have passed or not. */
fun GameState.followers(): List<SeatId> = round.strategicAction?.let { clockwiseFrom(it.seat).drop(1) }.orEmpty()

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

/** Someone has taken the custodians token, so there are agenda phases from now on. */
fun GameState.custodiansTaken(): Boolean = score.grants.any { it.source == VpSource.Custodians }

/** The agenda phase once the custodians are gone, until then the next round. */
fun GameState.phaseAfterStatus(): Phase = if (custodiansTaken()) Phase.Agenda else Phase.Strategy

/** The seats still in the round, starting after [seat] and ending with it. */
private fun GameState.following(seat: SeatId?): List<SeatId> {
    val order = initiativeOrder()
    val start = if (seat == null) 0 else order.indexOf(seat) + 1
    return (order.drop(start) + order.take(start)).filter { it !in round.passed }
}
