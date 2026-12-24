package orrery.combat

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import orrery.catalog.CombatWindow
import orrery.catalog.RollType

/** What a fight waits for. New kinds of step join the queue in [Fight.steps]. */
@Serializable
sealed interface FightStep {
    /**
     * [side] rolls for its units: before the first round for space cannon, then in it for an ambush and a
     * barrage, where it has them, and in each for combat. Space cannon and an ambush are optional: [Play.HoldFire].
     */
    @Serializable
    @SerialName("roll")
    data class Roll(val side: Side, val roll: RollType = RollType.Combat) : FightStep

    /**
     * The owner of [side]'s ships says which of them take the [hits]. [nonFighter] of these go to fighters only when no
     * other ship is left.
     */
    @Serializable
    @SerialName("takeHits")
    data class TakeHits(val side: Side, val hits: Int, val nonFighter: Int = 0) : FightStep

    /**
     * A moment at which a card may be played. It is never waited for, since nobody can know who holds what: it joins
     * [Fight.open] when the battle comes to it. It comes [again] after hits that were taken in it.
     */
    @Serializable
    @SerialName("window")
    data class Window(val window: CombatWindow, val again: Boolean = false) : FightStep

    /** [effect] works on the ships of side [on]. It is never waited for: where there is a choice, [Choose] follows. */
    @Serializable
    @SerialName("settle")
    data class Settle(val on: Side, val effect: Aftermath) : FightStep

    /**
     * [side] says which [ships] of side [on], this many, [effect] works on. With [Aftermath.Capacity] these can be
     * ground forces too; it comes after space cannon fire, and when the fight has its [Fight.ending] already.
     */
    @Serializable
    @SerialName("choose")
    data class Choose(val side: Side, val effect: Aftermath, val on: Side, val ships: Int) : FightStep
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

    /**
     * Space cannon left a side without a ship, so that there was no combat and nobody has won one. Only [standing] has
     * ships left, or nobody.
     */
    @Serializable
    @SerialName("noCombat")
    data class NoCombat(val standing: Side?) : Ending

    /** The players ended it, and nobody has won. */
    @Serializable
    @SerialName("draw")
    data object Draw : Ending

    /** Neither side can ever hit. */
    @Serializable
    @SerialName("stalemate")
    data object Stalemate : Ending
}
