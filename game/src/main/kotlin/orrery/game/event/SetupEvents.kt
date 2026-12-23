package orrery.game.event

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import orrery.catalog.RulesetConfig
import orrery.game.Seat
import orrery.game.SeatId

@Serializable
sealed interface SetupEvent : GameEvent

/** Exactly one, in the first act. [speaker] is the first speaker; `SpeakerSet` moves the token later. */
@Serializable
@SerialName("gameCreated")
data class GameCreated(val seats: List<Seat>, val ruleset: RulesetConfig, val speaker: SeatId) : SetupEvent
