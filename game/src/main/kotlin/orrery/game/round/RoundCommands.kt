package orrery.game.round

import orrery.catalog.Ruleset
import orrery.catalog.StrategyCardId
import orrery.game.SeatId
import orrery.game.clock.bonusFor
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
import orrery.game.event.StrategyCardUnplayed
import orrery.game.event.StrategyCardsRenamed
import orrery.game.event.StrategyCardsSet
import orrery.game.event.TurnEnded
import orrery.game.event.TurnKept
import orrery.game.log.GameState
import orrery.game.log.after
import orrery.game.log.keepingTurn
import orrery.game.log.setPassed
import orrery.game.score.isOver
import orrery.game.setup.isPlaying
import orrery.game.sheet.readyCards
import orrery.game.sheet.readyPlanets

// Every command gives nothing where it makes no sense: on a repeated tap, and once the game is over.

/**
 * [seat], the one the screen showed, picks [card], which goes [to] one of the [pickTakers]. Nothing unless it is its
 * pick and nobody has the card.
 */
fun GameState.pick(card: StrategyCardId, seat: SeatId? = pickingSeat(), to: SeatId? = seat): List<GameEvent> {
    if (seat == null || seat != pickingSeat() || card in round.picks) return emptyList()
    val taker = to?.takeIf { it in pickTakers() } ?: return emptyList()
    return listOf(StrategyCardPicked(taker, card, by = seat.takeIf { it != taker }))
}

// [from] and [with] below are who the screen showed holding a card or token: nothing where that is no longer so.

/** A correction: [seat] holds [card] from now on. */
fun GameState.giveCard(card: StrategyCardId, seat: SeatId, from: SeatId? = round.picks[card]): List<GameEvent> =
    if (from != round.picks[card] || !isPlaying(seat)) emptyList() else setCards(mapOf(card to seat))

/** A correction: nobody holds [card]. */
fun GameState.putCardBack(card: StrategyCardId, from: SeatId? = round.picks[card]): List<GameEvent> =
    if (from != round.picks[card]) emptyList() else setCards(mapOf(card to null))

/** Two held cards change hands. Nothing unless two different seats hold them. */
fun GameState.swapCards(
    one: StrategyCardId,
    other: StrategyCardId,
    from: SeatId? = round.picks[one],
    with: SeatId? = round.picks[other],
): List<GameEvent> {
    val first = round.picks[one]
    val second = round.picks[other]
    val moved = first != from || second != with
    return if (moved || first == null || second == null || first == second || !isPlaying(first) || !isPlaying(second)) {
        emptyList()
    } else {
        setCards(mapOf(one to second, other to first))
    }
}

/** A wrong pick put right: whoever holds [wrong] holds [card] instead, which nobody had. */
fun GameState.replaceCard(
    wrong: StrategyCardId,
    card: StrategyCardId,
    from: SeatId? = round.picks[wrong],
): List<GameEvent> {
    val seat = round.picks[wrong]
    return if (seat == null || seat != from || card in round.picks || !isPlaying(seat)) {
        emptyList()
    } else {
        setCards(mapOf(card to seat, wrong to null))
    }
}

/** Once [turnsBegun], whoever has the turn keeps it. */
private fun GameState.setCards(holders: Map<StrategyCardId, SeatId?>): List<GameEvent> {
    val cards = setup.ruleset.strategyCards().map { it.id }
    val changes = holders.any { (card, seat) -> card in cards && round.picks[card] != seat }
    if (isOver() || round.phase == Phase.Agenda || !changes) return emptyList()
    val keeps = activeSeat()?.takeIf { turnsBegun() }
    return listOfNotNull(StrategyCardsSet(holders), keeps?.let(::TurnKept))
}

/** The cards the round knows that go by another id under [after], matched by initiative. */
internal fun GameState.cardRenames(after: Ruleset): List<GameEvent> {
    val inUse = round.picks.keys + round.tradeGoods.keys + round.played + setOfNotNull(round.strategicAction?.card)
    val next = after.strategyCards().associate { it.initiative to it.id }
    val names = setup.ruleset.strategyCards()
        .mapNotNull { card -> next[card.initiative]?.let { card.id to it } }
        .filter { (old, new) -> old != new && old in inUse }
        .toMap()
    return if (names.isEmpty()) emptyList() else listOf(StrategyCardsRenamed(names))
}

/** From the strategy phase to the turns, also with cards still to pick or none picked at all. */
fun GameState.startActionPhase(): List<GameEvent> = enter(Phase.Action, round.phase == Phase.Strategy)

/**
 * Ends the [turn] of [seat], both as the screen showed them. Nothing unless that turn is still on, so a repeat ends no
 * other one, also where the seat is alone in the round and its next turn follows at once.
 */
fun GameState.endTurn(seat: SeatId? = activeSeat(), turn: TurnId = turnId()): List<GameEvent> =
    listOfNotNull(seat?.takeIf { it == activeSeat() && turn == turnId() }?.let(::TurnEnded))

/** [seat] passes in its [turn], both as for [endTurn]. When it was the last one, the status phase begins. */
fun GameState.pass(seat: SeatId? = activeSeat(), turn: TurnId = turnId()): List<GameEvent> = when {
    seat == null || seat != activeSeat() || turn != turnId() -> emptyList()
    nextSeat() == null -> listOf(Passed(seat), PhaseEntered(Phase.Status))
    else -> listOf(Passed(seat))
}

/** [seat], the active one the screen showed, plays [card], if it holds it unused. */
fun GameState.play(card: StrategyCardId, seat: SeatId? = activeSeat()): List<GameEvent> =
    seat?.takeIf { holder -> holder == activeSeat() && unplayedCards(holder).any { it.id == card } }
        ?.let { listOf(StrategyCardPlayed(it, card)) }.orEmpty()

/**
 * A correction: [card] was not used this round. Nothing for one that is not marked so. Nobody passes before their
 * strategic action, so in the action phase a holder who had passed is back in.
 */
fun GameState.unplay(card: StrategyCardId): List<GameEvent> {
    if (isOver() || card !in round.played) return emptyList()
    val unused = listOf(StrategyCardUnplayed(card))
    val holder = round.picks[card] ?: return unused
    return unused + after(unused).setPassed(holder, false)
}

/** [used] is false for a seat that does not follow. Nothing once [card] is no longer the one being played. */
fun GameState.answerSecondary(
    seat: SeatId,
    used: Boolean,
    card: StrategyCardId? = round.strategicAction?.card,
    was: Boolean? = round.strategicAction?.answers?.get(seat),
): List<GameEvent> {
    val action = round.strategicAction
    val stale = card != action?.card || was != action?.answers?.get(seat)
    return if (stale || was == used || !mayAnswer(seat)) emptyList() else listOf(SecondaryAnswered(seat, used))
}

/** "Everyone's done": nobody has to answer [card] any more. */
fun GameState.closeSecondaries(card: StrategyCardId? = round.strategicAction?.card): List<GameEvent> =
    if (isOver() || card == null || card != round.strategicAction?.card) emptyList() else listOf(SecondariesClosed)

/** [seat] gets the speaker token, unless it has it. The first turn follows the token; once [turnsBegun] it stays. */
fun GameState.giveSpeaker(seat: SeatId, from: SeatId = speaker()): List<GameEvent> {
    if (from != speaker() || isOver() || !isPlaying(seat) || seat == speaker()) return emptyList()
    val set = listOf(SpeakerSet(seat))
    return if (turnsBegun()) keepingTurn(set) else set
}

/**
 * [seat] gets the token with initiative 0, unless it has it. Null takes back a token someone was given. The first turn
 * follows the token; once [turnsBegun] it stays.
 */
fun GameState.giveZeroToken(seat: SeatId?, from: SeatId? = zeroToken()): List<GameEvent> {
    val changes = if (seat == null) round.zeroToken != null else isPlaying(seat) && seat != zeroToken()
    if (from != zeroToken() || isOver() || !changes) return emptyList()
    val set = listOf(NaaluTokenSet(seat))
    return if (turnsBegun()) keepingTurn(set) else set
}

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
    val bonus = if (leave.isEmpty()) emptyList() else bonusFor(next)
    return if (leave.isNotEmpty() &&
        StatusStep.ReadyCards in stepsToDo()
    ) {
        leave + readyCards() + bonus
    } else {
        leave + bonus
    }
}

/**
 * On to the next round. Nothing in a strategy phase or while a seat is active, so a repeat skips no round. Leaving the
 * agenda phase readies the planets.
 */
fun GameState.nextRound(): List<GameEvent> {
    val leave = enter(Phase.Strategy, round.phase != Phase.Strategy && activeSeat() == null)
    val bonus = if (leave.isEmpty()) emptyList() else bonusFor(Phase.Strategy)
    return if (leave.isNotEmpty() && round.phase == Phase.Agenda) leave + readyPlanets() + bonus else leave + bonus
}

private fun GameState.enter(phase: Phase, allowed: Boolean): List<GameEvent> =
    if (allowed && !isOver()) listOf(PhaseEntered(phase)) else emptyList()
