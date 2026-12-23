package orrery.game.event

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import orrery.catalog.ExpeditionSliceId
import orrery.game.SeatId

@Serializable
sealed interface FrontierEvent : GameEvent

/** The slice is [seat]'s from now on. It has one claimant: on a claimed slice this takes it from whoever had it. */
@Serializable
@SerialName("sliceClaimed")
data class SliceClaimed(val seat: SeatId, val slice: ExpeditionSliceId) : FrontierEvent

/** Whether [seat] has its faction's breakthrough from now on. Gaining it while the Fracture is closed owes a roll. */
@Serializable
@SerialName("breakthroughSet")
data class BreakthroughSet(val seat: SeatId, val owned: Boolean) : FrontierEvent

/** The die [seat] rolled for the Fracture showed [value]; the ruleset says whether that opens it. */
@Serializable
@SerialName("fractureRolled")
data class FractureRolled(val seat: SeatId, val value: Int) : FrontierEvent

/** The Fracture is in play or not, whatever was rolled. Either way no roll is owed any more. */
@Serializable
@SerialName("fractureOpenSet")
data class FractureOpenSet(val open: Boolean) : FrontierEvent
