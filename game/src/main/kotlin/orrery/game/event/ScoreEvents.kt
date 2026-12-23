package orrery.game.event

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import orrery.game.GrantId
import orrery.game.SeatId
import orrery.game.score.VpSource

@Serializable
sealed interface ScoreEvent : GameEvent

/** [points] may be negative, for a point that is lost without a grant to revoke. */
@Serializable
@SerialName("vpGranted")
data class VpGranted(val grant: GrantId, val seat: SeatId, val source: VpSource, val points: Int) : ScoreEvent

@Serializable
@SerialName("vpRevoked")
data class VpRevoked(val grant: GrantId) : ScoreEvent

/** [seat] has won. */
@Serializable
@SerialName("gameEnded")
data class GameEnded(val seat: SeatId) : ScoreEvent

@Serializable
@SerialName("gameReopened")
data object GameReopened : ScoreEvent
