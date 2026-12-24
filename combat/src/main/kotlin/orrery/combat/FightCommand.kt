package orrery.combat

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import orrery.catalog.RollType

/**
 * What a player does in a [Fight]. It names the [Fight.moment] that the player saw, and every command that does
 * something moves that on. So a second tap, or a command that comes late from elsewhere, does nothing.
 */
@Serializable
sealed interface FightCommand {
    val moment: Int

    /** [side] says that it will retreat after the round, or that it stays after all. */
    @Serializable
    @SerialName("announce")
    data class Announce(override val moment: Int, val side: Side, val leaves: Boolean) : FightCommand

    @Serializable
    @SerialName("roll")
    data class Roll(override val moment: Int, val side: Side, val roll: RollType = RollType.Combat) : FightCommand

    @Serializable
    @SerialName("take")
    data class Take(override val moment: Int, val side: Side, val losses: Losses) : FightCommand

    /** [side] chooses the [ships] that [effect] works on, for the [FightStep.Choose] that is due. */
    @Serializable
    @SerialName("choose")
    data class Choose(override val moment: Int, val side: Side, val effect: Aftermath, val ships: Set<Int>) :
        FightCommand

    /** [side] plays [card], when it has a name to go by, or uses an ability: [play] is what it does. */
    @Serializable
    @SerialName("play")
    data class Play(override val moment: Int, val side: Side, val play: orrery.combat.Play, val card: String? = null) :
        FightCommand

    /** The play at this place in [Fight.plays] was [card]. It changes nothing else. */
    @Serializable
    @SerialName("name")
    data class Name(override val moment: Int, val play: Int, val card: String?) : FightCommand
}

/** What [side] played in [round], and the name of the [card] where somebody said it. */
@Serializable
data class PlayedCard(val round: Int, val side: Side, val play: Play, val card: String? = null)
