package orrery.game.event

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import orrery.catalog.StrategyCardId
import orrery.game.SeatId
import orrery.game.round.Phase
import orrery.game.round.StatusStep

@Serializable
sealed interface RoundEvent : GameEvent

/**
 * The seat takes the card and the trade goods on it. [by] is who picked it where that is another seat, which a law can
 * bring about. Null says that the seat picked it itself, or in a game from before the field that nobody knows better.
 */
@Serializable
@SerialName("strategyCardPicked")
data class StrategyCardPicked(val seat: SeatId, val card: StrategyCardId, val by: SeatId? = null) : RoundEvent

/**
 * A correction: [holders] says for each strategy card that changes hands who holds it now, null for nobody. The turn
 * follows from the new cards, unless a [TurnKept] comes after it.
 */
@Serializable
@SerialName("strategyCardsSet")
data class StrategyCardsSet(val holders: Map<StrategyCardId, SeatId?>) : RoundEvent

/**
 * [seat]'s strategy cards go back to the common area, as when it is eliminated while the cards are picked. Unlike a
 * card a correction takes back, they keep none of the trade goods the seat collected with them.
 */
@Serializable
@SerialName("strategyCardsReturned")
data class StrategyCardsReturned(val seat: SeatId) : RoundEvent

/**
 * Strategy cards go by another id from now on, as when another box brings its own version of them. Whatever the round
 * holds about a card stays with it.
 */
@Serializable
@SerialName("strategyCardsRenamed")
data class StrategyCardsRenamed(val names: Map<StrategyCardId, StrategyCardId>) : RoundEvent

/** The active seat takes its strategic action with a card it holds; the others may follow from now on. */
@Serializable
@SerialName("strategyCardPlayed")
data class StrategyCardPlayed(val seat: SeatId, val card: StrategyCardId) : RoundEvent

/**
 * A correction: [card] has not been used this round after all. If it is the card being followed, that ends; if it is
 * the one played in the turn that is on, the seat has its strategic action again.
 */
@Serializable
@SerialName("strategyCardUnplayed")
data class StrategyCardUnplayed(val card: StrategyCardId) : RoundEvent

/**
 * The seat has followed the strategy card being played, or has said that it will not when not [used]. A later answer
 * takes the place of an earlier one; an app from before that keeps the earlier, and closes the card at the same time.
 */
@Serializable
@SerialName("secondaryAnswered")
data class SecondaryAnswered(val seat: SeatId, val used: Boolean) : RoundEvent

/** Whoever has not answered yet does not have to. */
@Serializable
@SerialName("secondariesClosed")
data object SecondariesClosed : RoundEvent

@Serializable
@SerialName("turnEnded")
data class TurnEnded(val seat: SeatId) : RoundEvent

/** Also ends the seat's turn. */
@Serializable
@SerialName("passed")
data class Passed(val seat: SeatId) : RoundEvent

/**
 * Entering [Phase.Strategy] begins the next round; a new game is already in the first. Entering [Phase.Action] after
 * strategy cards were picked puts a trade good on each one left over.
 */
@Serializable
@SerialName("phaseEntered")
data class PhaseEntered(val phase: Phase) : RoundEvent

/** The table has done this step; steps may be done in any order. */
@Serializable
@SerialName("statusStepDone")
data class StatusStepDone(val step: StatusStep) : RoundEvent

@Serializable
@SerialName("speakerSet")
data class SpeakerSet(val seat: SeatId) : RoundEvent

/**
 * The seat now holds the token with initiative 0; null puts it back where it belongs. When a seat plays the faction
 * that owns the token, it goes back there by itself with the next round. Otherwise it stays.
 */
@Serializable
@SerialName("naaluTokenSet")
data class NaaluTokenSet(val seat: SeatId?) : RoundEvent

/** A correction: it is this seat's turn. */
@Serializable
@SerialName("activeSeatSet")
data class ActiveSeatSet(val seat: SeatId) : RoundEvent

/** A correction: the seat has passed, or is back in the round. It ends no turn. */
@Serializable
@SerialName("passedSet")
data class PassedSet(val seat: SeatId, val passed: Boolean) : RoundEvent

/**
 * The turn stays with this seat, and what it has done in it stays done, although the same act changes the order of
 * turns.
 */
@Serializable
@SerialName("turnKept")
data class TurnKept(val seat: SeatId) : RoundEvent
