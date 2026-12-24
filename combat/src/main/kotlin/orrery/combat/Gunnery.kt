package orrery.combat

import kotlinx.serialization.Serializable
import orrery.catalog.CombatEffect
import orrery.catalog.Dice
import orrery.catalog.EffectTarget
import orrery.catalog.RollType
import orrery.catalog.UnitAbility
import orrery.catalog.UnitId
import orrery.catalog.UnitProfile
import orrery.catalog.UnitSelector
import orrery.catalog.UnitType

/** An effect in play. [firstRound]: a card or leader spent when the fighting starts. */
@Serializable
data class Active(val effect: CombatEffect, val firstRound: Boolean = false)

/** What the cards of a side do: [effects] for the whole side, [texts] while a unit of that card stands. */
@Serializable
data class Powers(val effects: List<Active> = emptyList(), val texts: Map<UnitId, List<CombatEffect>> = emptyMap()) {
    fun of(card: UnitProfile): List<CombatEffect> = texts[card.id].orEmpty()

    /** The effect of this kind for the whole side. */
    internal inline fun <reified E : CombatEffect> effect(): E? = effects.firstNotNullOfOrNull { it.effect as? E }

    /** Whether this side has switched off [ability] on the enemy's [card]. */
    internal fun disables(card: UnitProfile, ability: UnitAbility): Boolean = effects.any { (effect) ->
        effect is CombatEffect.RemoveAbility && effect.target == EffectTarget.Opponent && ability in effect.ability &&
            card.type.selector in effect.units
    }
}

/**
 * What each unit of one kind rolls: [dice] that hit when the face with [bonus] is at least [hitsOn]. The hits of
 * [heavy] ones go to non-fighter ships while there are any.
 */
internal data class Shot(
    val dice: Int,
    val hitsOn: Int,
    val bonus: Int,
    val critical: Critical? = null,
    val heavy: Boolean = false,
) {
    /** The face that hits. */
    val needs get() = hitsOn - bonus
}

/** The dice of one side and all that changes them, for the odds and for a battle that is played out. */
internal class Gunnery(
    private val field: Battlefield,
    private val own: Powers,
    private val enemy: Powers,
    private val combatBonus: Int,
    private val combatReroll: Boolean,
) {
    /**
     * The combat dice of a [card] while units with these [texts] stand beside it. [targets] is how many non-fighter
     * ships the enemy has.
     */
    fun combat(card: UnitProfile, texts: List<CombatEffect>, firstRound: Boolean, targets: Int): Shot? {
        val roll = card.combat ?: return null
        val printed = when (val dice = roll.dice) {
            is Dice.Fixed -> dice.count
            Dice.PerOpponentNonFighterShip -> targets
        }
        val heavy = texts.firstNotNullOfOrNull { it as? CombatEffect.RestrictAssignment }
        return Shot(
            dice = printed + texts.count { it is CombatEffect.ExtraDice && card.type == UnitType.Mech },
            hitsOn = roll.hitsOn,
            bonus = combatBonus + bonus(RollType.Combat, card, firstRound) + textBonus(card, texts),
            critical = own.of(card).firstNotNullOfOrNull { it as? CombatEffect.ExtraHits }
                ?.let { Critical(checkNotNull(it.perNaturalDieAtLeast), it.value.fixed) },
            heavy = heavy != null && (heavy in own.of(card) || card.type.selector in heavy.units),
        )
    }

    /** The dice of a [card] for a unit ability, or null where it has none of this [kind]. */
    fun ability(card: UnitProfile, kind: RollType): Shot? = card.ability(kind)?.let {
        val heavy = kind == RollType.SpaceCannon && field == Battlefield.Space &&
            own.effect<CombatEffect.RestrictAssignment>() != null
        Shot(it.dice, it.hitsOn, bonus(kind, card, firstRound = false), heavy = heavy)
    }

    /** What standing units add to the combat rolls of [card]. */
    private fun textBonus(card: UnitProfile, texts: List<CombatEffect>): Int {
        val others = texts.filterIsInstance<CombatEffect.RollModifier>()
            .filter { UnitSelector.OwnOtherShips in it.units && it !in own.of(card) }
        val shielded = card.type == UnitType.Infantry &&
            texts.any { it is CombatEffect.IgnoreAbility && it.ability == UnitAbility.Fragile }
        val fragile = if (shielded) modifiers(own.effects).filter { it.isFragile }.sumOf { it.value.fixed } else 0
        return others.sumOf { it.value.fixed } - fragile
    }

    /** The only standing penalty a side has on its own combat rolls. */
    private val CombatEffect.RollModifier.isFragile get() =
        target == EffectTarget.Self && RollType.Combat in rolls && value.fixed < 0

    private fun active(firstRound: Boolean) = own.effects.filter { firstRound || !it.firstRound }.map { it.effect }

    /** Dice more for a whole roll. They go to the unit [best] finds. */
    fun extraDice(kind: RollType, firstRound: Boolean): Int = active(firstRound)
        .filterIsInstance<CombatEffect.ExtraDice>().filter { kind in it.rolls }.sumOf { it.value.fixed }

    /** Whether every miss is rolled once more. */
    fun rerolls(kind: RollType, firstRound: Boolean): Boolean = (kind == RollType.Combat && combatReroll) ||
        active(firstRound).any { it is CombatEffect.Reroll && kind in it.rolls }

    /** What the hits of a roll are multiplied by. */
    fun multiplier(kind: RollType): Int = active(firstRound = false).filterIsInstance<CombatEffect.MultiplyHits>()
        .filter { kind in it.rolls }.fold(1) { all, it -> all * it.value.fixed }

    private fun modifiers(from: List<Active>) = from.mapNotNull { it.effect as? CombatEffect.RollModifier }

    private fun bonus(kind: RollType, card: UnitProfile, firstRound: Boolean): Int {
        fun sum(from: List<Active>, target: EffectTarget) = modifiers(from.filter { firstRound || !it.firstRound })
            .filter { it.target == target && kind in it.rolls && it.covers(card) }
            .sumOf { it.value.fixed }
        return sum(own.effects, EffectTarget.Self) + sum(enemy.effects, EffectTarget.Opponent)
    }

    private fun CombatEffect.RollModifier.covers(card: UnitProfile) =
        units.isEmpty() || card.type.selector in units || (UnitSelector.Ships in units && card.isShip)
}

/** The one most likely to hit, which gets an extra die: of equals the first. */
internal fun <T> List<T>.best(needs: (T) -> Int): T? = minByOrNull(needs)
