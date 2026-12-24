package orrery.combat

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import orrery.catalog.RollType
import orrery.catalog.UnitProfile
import orrery.catalog.UnitType

/** Which ships of a side a bonus is for. */
@Serializable
sealed interface Rollers {
    @Serializable
    @SerialName("all")
    data object All : Rollers

    @Serializable
    @SerialName("type")
    data class OfType(val unit: UnitType) : Rollers

    @Serializable
    @SerialName("ship")
    data class One(val ship: Int) : Rollers
}

/**
 * What a card or an ability does to a [Fight], for whatever the engine does not play by itself. [on] is the side whose
 * dice, hits or ships it changes, whoever plays it. [Fight.fits] says whether one would do anything now.
 */
@Serializable
sealed interface Play {
    val on: Side

    /**
     * [amount] on every die of [rolls]: for this round, or with [wholeBattle] from now on. Dice of this round that lie
     * already and can still change have it too.
     */
    @Serializable
    @SerialName("bonus")
    data class Bonus(
        override val on: Side,
        val amount: Int,
        val rolls: Set<RollType> = setOf(RollType.Combat),
        val ships: Rollers = Rollers.All,
        val wholeBattle: Boolean = false,
    ) : Play

    /** Rolls [dice] of the salvo on the table again, by their place in it. */
    @Serializable
    @SerialName("reroll")
    data class Reroll(override val on: Side, val dice: Set<Int>) : Play

    /** [amount] on the one [die] of the salvo on the table. */
    @Serializable
    @SerialName("changeDie")
    data class ChangeDie(override val on: Side, val die: Int, val amount: Int) : Play

    /** One die more for [ship] in this round. It is rolled at once when the others lie already. */
    @Serializable
    @SerialName("extraDie")
    data class ExtraDie(override val on: Side, val ship: Int, val roll: RollType = RollType.Combat) : Play

    /** Up to [hits] on [on]'s ships are no more. */
    @Serializable
    @SerialName("cancelHits")
    data class CancelHits(override val on: Side, val hits: Int) : Play

    /**
     * [hits] more for [on] to take; with [nonFighterFirst] fighters take them only when no other ship is left.
     *
     * While space cannon are due they count as cannon fire: what has no room then goes at once, and a side without
     * ships leaves no combat. After that, or where neither side has cannon, they belong to the first round, since
     * abilities at its start make hits too. What a third player's cannon do there is followed up by hand, with [Remove].
     */
    @Serializable
    @SerialName("addHits")
    data class AddHits(override val on: Side, val hits: Int, val nonFighterFirst: Boolean = false) : Play

    /** Destroys a [ship] that has just sustained a hit; the other losses of that answer are chosen anew. */
    @Serializable
    @SerialName("directHit")
    data class DirectHit(override val on: Side, val ship: Int) : Play

    @Serializable
    @SerialName("destroy")
    data class Destroy(override val on: Side, val ships: Set<Int>) : Play

    /** Damages without a hit: no Direct Hit can follow. */
    @Serializable
    @SerialName("damage")
    data class Damage(override val on: Side, val ships: Set<Int>) : Play

    @Serializable
    @SerialName("repair")
    data class Repair(override val on: Side, val ships: Set<Int>) : Play

    @Serializable
    @SerialName("add")
    data class Add(override val on: Side, val card: UnitProfile, val count: Int = 1) : Play

    /**
     * Takes ships off the table without destroying them. Hits on a side without a ship are for nobody, also when one
     * joins later. So who puts another ship in the place of the only one adds it first.
     */
    @Serializable
    @SerialName("remove")
    data class Remove(override val on: Side, val ships: Set<Int>) : Play

    /** [on] has to retreat after this round, or cannot. */
    @Serializable
    @SerialName("retreat")
    data class Retreat(override val on: Side, val leaves: Boolean) : Play

    /**
     * [on] rolls [dice] that hit on [hitsOn], for a card that has dice of its own. [Fight.freeRoll] has the faces. What
     * they do is for the players, by another play.
     */
    @Serializable
    @SerialName("freeRoll")
    data class FreeRoll(override val on: Side, val dice: Int, val hitsOn: Int) : Play

    /** [on] does not fire its space cannon, or makes no ambush, which it was about to. */
    @Serializable
    @SerialName("holdFire")
    data class HoldFire(override val on: Side) : Play

    /** The battle is over and nobody has won. */
    @Serializable
    @SerialName("draw")
    data class Draw(override val on: Side) : Play
}
