package orrery.game.event

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import orrery.catalog.ObjectiveId
import orrery.game.GrantId
import orrery.game.SeatId
import orrery.game.score.VpSource

@Serializable
sealed interface ScoreEvent : GameEvent

/**
 * [points] may be negative, for a point that is lost without a grant to revoke. With [capped] the score moves from what
 * the table sees and stops at 0 and the target. Without it, as in games from before the field, the points add to a sum
 * that goes past both. [round] is set where the point takes the place of one from an earlier round, which it then counts
 * for. Null is the round it is given in.
 */
@Serializable
@SerialName("vpGranted")
data class VpGranted(
    val grant: GrantId,
    val seat: SeatId,
    val source: VpSource,
    val points: Int,
    val capped: Boolean = false,
    val round: Int? = null,
) : ScoreEvent

/**
 * With [emptied] the grant was the seat's last one while its score was not at 0, which the floor at 0 can leave behind,
 * and the score goes back to 0. A revocation without it, as in games from before the field, leaves such a score.
 */
@Serializable
@SerialName("vpRevoked")
data class VpRevoked(val grant: GrantId, val emptied: Boolean = false) : ScoreEvent

/** A public objective is turned face up. */
@Serializable
@SerialName("objectiveRevealed")
data class ObjectiveRevealed(val objective: ObjectiveId) : ScoreEvent

/** A public objective goes back out of play; the act revokes its grants too. */
@Serializable
@SerialName("objectiveRemoved")
data class ObjectiveRemoved(val objective: ObjectiveId) : ScoreEvent

/** How many secret objectives the seat has, scored or not. */
@Serializable
@SerialName("secretCountSet")
data class SecretCountSet(val seat: SeatId, val count: Int) : ScoreEvent

/** [seat] has won. */
@Serializable
@SerialName("gameEnded")
data class GameEnded(val seat: SeatId) : ScoreEvent

@Serializable
@SerialName("gameReopened")
data object GameReopened : ScoreEvent
