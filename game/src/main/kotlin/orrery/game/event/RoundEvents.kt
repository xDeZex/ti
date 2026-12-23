package orrery.game.event

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import orrery.game.SeatId
import orrery.game.round.Phase

@Serializable
sealed interface RoundEvent : GameEvent

@Serializable
@SerialName("turnEnded")
data class TurnEnded(val seat: SeatId) : RoundEvent

/** Also ends the seat's turn. */
@Serializable
@SerialName("passed")
data class Passed(val seat: SeatId) : RoundEvent

/** Entering [Phase.Strategy] begins the next round. A new game is already in the first. */
@Serializable
@SerialName("phaseEntered")
data class PhaseEntered(val phase: Phase) : RoundEvent
