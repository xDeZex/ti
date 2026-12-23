package orrery.game.event

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import orrery.catalog.FactionId
import orrery.catalog.RulesetConfig
import orrery.game.PlayerColor
import orrery.game.Seat
import orrery.game.SeatId

@Serializable
sealed interface SetupEvent : GameEvent

/** Exactly one, in the first act. [speaker] is the first speaker; `SpeakerSet` moves the token later. */
@Serializable
@SerialName("gameCreated")
data class GameCreated(val seats: List<Seat>, val ruleset: RulesetConfig, val speaker: SeatId) : SetupEvent

/** What [seat] holds from now on; all of it, so a null [faction] is a seat without one. */
@Serializable
@SerialName("seatEdited")
data class SeatEdited(val seat: SeatId, val name: String, val color: PlayerColor, val faction: FactionId? = null) :
    SetupEvent

/** The boxes, VP target and galactic events of the game from now on. */
@Serializable
@SerialName("rulesetEdited")
data class RulesetEdited(val ruleset: RulesetConfig) : SetupEvent

/** [seat] is out of the game from now on, or back in it when not [eliminated]. */
@Serializable
@SerialName("eliminatedSet")
data class EliminatedSet(val seat: SeatId, val eliminated: Boolean) : SetupEvent
