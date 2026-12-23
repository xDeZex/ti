package orrery.combat

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import orrery.catalog.RollType

/**
 * What a player does in a [Fight]. It names the round and the step the player saw, so that a second tap, or a command
 * that comes late from elsewhere, does nothing to the next one. A play can bring a step back, so where that matters the
 * command also says how many plays the player had seen.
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
    data class Roll(override val round: Int, val side: Side, val roll: RollType = RollType.Combat) : FightCommand

    @Serializable
    @SerialName("take")
    data class Take(override val round: Int, val side: Side, val losses: Losses, val seen: Int) : FightCommand

    /** [side] chooses the [ships] for the [FightStep.Choose] that is due. */
    @Serializable
    @SerialName("choose")
    data class Choose(override val round: Int, val side: Side, val ships: Set<Int>, val seen: Int) : FightCommand

    /** [side] plays [card], when it has a name to go by, or uses an ability: [play] is what it does. */
    @Serializable
    @SerialName("play")
    data class Play(
        override val round: Int,
        val seen: Int,
        val side: Side,
        val play: orrery.combat.Play,
        val card: String? = null,
    ) : FightCommand

    /** The play at this place in [Fight.plays] was [card]. It may be said in any round, and changes nothing else. */
    @Serializable
    @SerialName("name")
    data class Name(override val round: Int, val play: Int, val card: String?) : FightCommand
}
