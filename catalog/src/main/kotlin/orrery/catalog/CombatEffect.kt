package orrery.catalog

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonClassDiscriminator

/**
 * One thing a [CombatModifier] does, told apart by `op` in the data. A term the model does not know fails the load,
 * so nothing is dropped silently.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
@JsonClassDiscriminator("op")
sealed interface CombatEffect {
    /** Adds [value] to roll results. */
    @Serializable
    @SerialName("rollModifier")
    data class RollModifier(
        val value: Amount,
        val rolls: List<RollType>,
        val target: EffectTarget? = null,
        @Serializable(with = UnitSelectorsSerializer::class)
        val units: List<UnitSelector> = emptyList(),
        val condition: EffectCondition? = null,
        val note: ModifierNote? = null,
        val singleDie: Boolean = false,
        val repeatable: Boolean = false,
        val replaces: CombatModifierId? = null,
    ) : CombatEffect

    /** Rolls [value] more dice. */
    @Serializable
    @SerialName("extraDice")
    data class ExtraDice(
        val value: Amount,
        val rolls: List<RollType>,
        val target: EffectTarget,
        val units: UnitSelector,
    ) : CombatEffect

    /** Sets the number of dice. */
    @Serializable
    @SerialName("diceCount")
    data class DiceCount(val value: Amount, val units: UnitSelector) : CombatEffect

    /** Adds [value] hits to a roll that hit. */
    @Serializable
    @SerialName("extraHits")
    data class ExtraHits(
        val value: Amount,
        val rolls: List<RollType> = emptyList(),
        val units: UnitSelector? = null,
        val perNaturalDieAtLeast: Int? = null,
        val condition: EffectCondition? = null,
    ) : CombatEffect

    /** Multiplies the hits rolled. */
    @Serializable
    @SerialName("multiplyHits")
    data class MultiplyHits(val value: Amount, val rolls: List<RollType>, val scope: CombatScope? = null) :
        CombatEffect

    /** Rerolls own dice. */
    @Serializable
    @SerialName("reroll")
    data class Reroll(
        val rolls: List<RollType>,
        val scope: RerollScope,
        val modifier: Int? = null,
        val penalty: SacrificePenalty? = null,
    ) : CombatEffect

    /** Makes [target] reroll. */
    @Serializable
    @SerialName("forceReroll")
    data class ForceReroll(val target: EffectTarget, val rolls: List<RollType>, val scope: RerollScope) : CombatEffect

    /** Repeats a round of combat. */
    @Serializable
    @SerialName("rerollRound")
    data object RerollRound : CombatEffect

    /** [target] does not make these rolls. */
    @Serializable
    @SerialName("preventRolls")
    data class PreventRolls(val target: EffectTarget, val rolls: List<RollType>) : CombatEffect

    /** An extra roll that produces hits. */
    @Serializable
    @SerialName("rollForHits")
    data class RollForHits(
        val dice: Int? = null,
        val hitsOn: Amount,
        val target: EffectTarget? = null,
        @Serializable(with = UnitSelectorsSerializer::class)
        val units: List<UnitSelector> = emptyList(),
        val maxUnits: Int? = null,
        val assignedBy: Chooser? = null,
        val mirrorOnSelf: Boolean = false,
        val effect: FollowUp? = null,
    ) : CombatEffect

    /** A roll that destroys units. */
    @Serializable
    @SerialName("rollForDestroy")
    data class RollForDestroy(val dice: Int, val hitsOn: Amount, val perEnemyUnit: Boolean = false) : CombatEffect

    /** Produces hits without a roll. */
    @Serializable
    @SerialName("produceHits")
    data class ProduceHits(
        val value: Amount,
        val target: EffectTarget? = null,
        val assignedBy: Chooser? = null,
        val condition: EffectCondition? = null,
    ) : CombatEffect

    /** Cancels up to [value] hits. */
    @Serializable
    @SerialName("cancelHits")
    data class CancelHits(
        val value: Amount,
        val rolls: List<RollType> = emptyList(),
        val via: Via? = null,
        val protects: UnitSelector? = null,
    ) : CombatEffect

    /** Sustaining one hit cancels [value]. */
    @Serializable
    @SerialName("sustainCancels")
    data class SustainCancels(val value: Amount) : CombatEffect

    /** Limits which units may take hits. */
    @Serializable
    @SerialName("restrictAssignment")
    data class RestrictAssignment(
        val target: EffectTarget? = null,
        val to: UnitSelector? = null,
        @Serializable(with = UnitSelectorsSerializer::class)
        val units: List<UnitSelector> = emptyList(),
        val what: AssignmentRule? = null,
    ) : CombatEffect

    /** Destroy own units to produce hits. */
    @Serializable
    @SerialName("sacrificeForHit")
    data class SacrificeForHit(
        val units: List<UnitSelector>,
        val hits: Int,
        val assignedBy: Chooser,
        val restrict: UnitSelector? = null,
    ) : CombatEffect

    /** Destroy an own unit to destroy [value] enemy ones. */
    @Serializable
    @SerialName("sacrificeForDestroy")
    data class SacrificeForDestroy(val value: Amount, val units: UnitSelector) : CombatEffect

    /** Destroys units without hits. */
    @Serializable
    @SerialName("destroyUnit")
    data class DestroyUnit(
        val target: EffectTarget? = null,
        val units: UnitSelector? = null,
        val chosenBy: Chooser? = null,
        val condition: EffectCondition? = null,
        val perDieResult: List<Int> = emptyList(),
    ) : CombatEffect

    /** Damages units. */
    @Serializable
    @SerialName("damageShips")
    data class DamageShips(val target: EffectTarget, val value: Amount, val units: UnitSelector) : CombatEffect

    /** Repairs damaged units. */
    @Serializable
    @SerialName("repair")
    data class Repair(
        val value: Amount? = null,
        val units: UnitSelector? = null,
        val condition: EffectCondition? = null,
    ) : CombatEffect

    /** Captures destroyed units. */
    @Serializable
    @SerialName("capture")
    data class Capture(val target: EffectTarget? = null, val units: UnitSelector? = null) : CombatEffect

    /** Takes units out of the combat without destroying them. */
    @Serializable
    @SerialName("removeUnits")
    data class RemoveUnits(val target: EffectTarget, val units: UnitSelector? = null) : CombatEffect

    /** Removes a moving ship on any of these die results. */
    @Serializable
    @SerialName("removeOnRoll")
    data class RemoveOnRoll(val values: List<Int>) : CombatEffect

    /** Destroyed units may come back. */
    @Serializable
    @SerialName("returnLater")
    data object ReturnLater : CombatEffect

    /** Adds units to the combat. */
    @Serializable
    @SerialName("addUnits")
    data class AddUnits(
        val value: Amount? = null,
        val ship: UnitSelector? = null,
        val ground: GroundAddition? = null,
        val condition: EffectCondition? = null,
    ) : CombatEffect

    /** Swaps [unit] for [replacement]. */
    @Serializable
    @SerialName("replaceUnit")
    data class ReplaceUnit(
        val target: EffectTarget? = null,
        val unit: ReplacementUnit,
        @SerialName("with_")
        val replacement: ReplacementUnit? = null,
        val condition: EffectCondition? = null,
    ) : CombatEffect

    /** A stronger version of these modifiers is in play. */
    @Serializable
    @SerialName("replaceEffect")
    data class ReplaceEffect(val ids: List<CombatModifierId>) : CombatEffect

    /** Gives [value] units a galvanize token. */
    @Serializable
    @SerialName("galvanize")
    data class Galvanize(val value: Amount) : CombatEffect

    /** [target] cannot use these abilities. */
    @Serializable
    @SerialName("preventUse")
    data class PreventUse(
        @Serializable(with = UnitAbilitiesSerializer::class)
        val ability: List<UnitAbility> = emptyList(),
        val target: EffectTarget? = null,
        val units: UnitSelector? = null,
        val condition: EffectCondition? = null,
        val what: ProtectedUnits? = null,
    ) : CombatEffect

    /** Units lose these abilities. */
    @Serializable
    @SerialName("removeAbility")
    data class RemoveAbility(
        @Serializable(with = UnitAbilitiesSerializer::class)
        val ability: List<UnitAbility>,
        val target: EffectTarget? = null,
        val units: List<UnitSelector> = emptyList(),
        val condition: EffectCondition? = null,
    ) : CombatEffect

    /** An ability is ignored. */
    @Serializable
    @SerialName("ignoreAbility")
    data class IgnoreAbility(val ability: UnitAbility, val units: UnitSelector? = null) : CombatEffect

    /** Gives an ability. */
    @Serializable
    @SerialName("grantAbility")
    data class GrantAbility(
        val ability: UnitAbility,
        val hitsOn: Int? = null,
        val dice: Int? = null,
        val units: UnitSelector? = null,
        val source: AbilitySource? = null,
        val deepRange: Boolean = false,
    ) : CombatEffect

    /** Lends one unit's values to another. */
    @Serializable
    @SerialName("grantStats")
    data class GrantStats(
        val units: UnitSelector,
        @SerialName("from_")
        val from: BorrowedFrom,
        val stats: List<UnitStat>,
    ) : CombatEffect

    /** [target] cannot retreat. */
    @Serializable
    @SerialName("preventRetreat")
    data class PreventRetreat(val target: EffectTarget) : CombatEffect

    /** [target] must retreat. */
    @Serializable
    @SerialName("forceRetreat")
    data class ForceRetreat(val target: EffectTarget, val condition: EffectCondition? = null) : CombatEffect

    /** Retreats at once. */
    @Serializable
    @SerialName("immediateRetreat")
    data class ImmediateRetreat(val value: Amount) : CombatEffect

    /** Changes where a retreat may go. */
    @Serializable
    @SerialName("retreatRule")
    data class ChangeRetreatRule(val value: RetreatRule) : CombatEffect

    /** Ends the combat. */
    @Serializable
    @SerialName("endCombat")
    data class EndCombat(val result: CombatResult) : CombatEffect

    /** Starts a combat. */
    @Serializable
    @SerialName("forceCombat")
    data object ForceCombat : CombatEffect

    /** Jumps to a step of the tactical action. */
    @Serializable
    @SerialName("skipTo")
    data class SkipTo(val step: CombatStep) : CombatEffect

    /** Changes when or whom Bombardment hits. */
    @Serializable
    @SerialName("bombard")
    data class Bombard(
        val target: EffectTarget? = null,
        val rolls: List<RollType> = emptyList(),
        val condition: EffectCondition? = null,
    ) : CombatEffect

    /** Ground forces of two players share a planet. */
    @Serializable
    @SerialName("coexist")
    data object Coexist : CombatEffect

    /** A unit counts as a ground force. */
    @Serializable
    @SerialName("groundForce")
    data object ActAsGroundForce : CombatEffect

    /** Ground forces fight as ships. */
    @Serializable
    @SerialName("groundForcesAsShips")
    data object GroundForcesAsShips : CombatEffect

    /** Fighters fight as ground forces. */
    @Serializable
    @SerialName("fightersAsGroundForces")
    data object FightersAsGroundForces : CombatEffect

    /** These units sit the combat out. */
    @Serializable
    @SerialName("restrictParticipation")
    data class RestrictParticipation(val units: UnitSelector) : CombatEffect

    /** Moves ground forces around a combat. */
    @Serializable
    @SerialName("moveGroundForces")
    data class MoveGroundForces(val value: Amount? = null) : CombatEffect

    /** Changes the move value of ships. */
    @Serializable
    @SerialName("moveModifier")
    data class MoveModifier(val value: Amount) : CombatEffect

    /** Changes movement only. */
    @Serializable
    @SerialName("movement")
    data object Movement : CombatEffect

    /** Raises the fleet limit. */
    @Serializable
    @SerialName("fleetLimit")
    data class FleetLimit(val value: Amount) : CombatEffect

    /** Caps the fleet limit. */
    @Serializable
    @SerialName("fleetLimitCap")
    data class FleetLimitCap(val value: Amount) : CombatEffect

    /** Committing has a price. */
    @Serializable
    @SerialName("costToCommit")
    data class CostToCommit(val value: Amount, val unit: CostUnit) : CombatEffect

    /** Cancels an action card. */
    @Serializable
    @SerialName("cancelActionCard")
    data object CancelActionCard : CombatEffect

    /** Gains something after a combat. */
    @Serializable
    @SerialName("gain")
    data object Gain : CombatEffect

    /** Gains a technology. */
    @Serializable
    @SerialName("gainTechnology")
    data object GainTechnology : CombatEffect

    /** Gains a trade good. */
    @Serializable
    @SerialName("gainTradeGood")
    data object GainTradeGood : CombatEffect

    /** Researches a unit upgrade. */
    @Serializable
    @SerialName("researchUnitUpgrade")
    data object ResearchUnitUpgrade : CombatEffect

    /** Produces units. */
    @Serializable
    @SerialName("produce")
    data object Produce : CombatEffect

    /** A card changes hands. */
    @Serializable
    @SerialName("transferCard")
    data object TransferCard : CombatEffect

    /** Acts away from combat. */
    @Serializable
    @SerialName("outsideCombat")
    data class OutsideCombat(val what: OutsideAction? = null) : CombatEffect

    /** Ships ignore anomaly movement rules. */
    @Serializable
    @SerialName("ignoreAnomalyMovement")
    data object IgnoreAnomalyMovement : CombatEffect
}
