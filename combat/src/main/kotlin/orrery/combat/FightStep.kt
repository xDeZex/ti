package orrery.combat

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import orrery.catalog.CombatWindow

/** What a fight waits for. New kinds of step (space cannon, barrage) join the queue in [Fight.steps]. */
@Serializable
sealed interface FightStep {
    /** [side] rolls for its ships. */
    @Serializable
    @SerialName("roll")
    data class Roll(val side: Side) : FightStep

    /**
     * The owner of [side]'s ships says which of them take the [hits]. [nonFighter] of these go to fighters only when no
     * other ship is left.
     */
    @Serializable
    @SerialName("takeHits")
    data class TakeHits(val side: Side, val hits: Int, val nonFighter: Int = 0) : FightStep

    /**
     * A moment at which a card may be played. It is never waited for, since nobody can know who holds what: it joins
     * [Fight.open] when the battle comes to it.
     */
    @Serializable
    @SerialName("window")
    data class Window(val window: CombatWindow) : FightStep
}

@Serializable
sealed interface Ending {
    @Serializable
    @SerialName("won")
    data class Won(val side: Side) : Ending

    @Serializable
    @SerialName("retreated")
    data class Retreated(val side: Side) : Ending

    @Serializable
    @SerialName("bothGone")
    data object BothGone : Ending

    /** The players ended it, and nobody has won. */
    @Serializable
    @SerialName("draw")
    data object Draw : Ending

    /** Neither side can ever hit. */
    @Serializable
    @SerialName("stalemate")
    data object Stalemate : Ending
}
