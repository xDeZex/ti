package orrery.combat

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * What a player does in a [Fight]. It names the round and the step the player saw, so that a second tap, or a command
 * that comes late from elsewhere, does nothing to the next one.
 */
@Serializable
sealed interface FightCommand {
    val round: Int

    /** [side] says that it will retreat after the round, or that it stays after all. */
    @Serializable
    @SerialName("announce")
    data class Announce(override val round: Int, val side: Side, val leaves: Boolean) : FightCommand

    @Serializable
    @SerialName("roll")
    data class Roll(override val round: Int, val side: Side) : FightCommand

    @Serializable
    @SerialName("take")
    data class Take(override val round: Int, val side: Side, val losses: Losses) : FightCommand
}
