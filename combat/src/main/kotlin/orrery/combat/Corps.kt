package orrery.combat

import orrery.catalog.AbilityRoll
import orrery.catalog.Amount
import orrery.catalog.CombatEffect
import orrery.catalog.Dice
import orrery.catalog.EffectTarget
import orrery.catalog.RollType
import orrery.catalog.UnitAbility
import orrery.catalog.UnitProfile
import orrery.catalog.UnitSelector
import orrery.catalog.UnitType

/** Units of one kind that stand in the fight and can be lost. */
internal class Group(val card: UnitProfile, val size: Int, val texts: List<CombatEffect>) {
    val isFighter = card.type == UnitType.Fighter
    val sustains = card.abilities.sustainDamage
}

/** What the losing side may do with hits. */
internal enum class Assignment { Sustain, NoSustain, Barrage, RaidingBarrage }

/**
 * One side in battle. Its groups stand in the order they are lost. A state says how many of each group are whole and
 * how many are damaged; states are numbered as they are met, and [full] is the first.
 */
internal class Corps(private val field: Battlefield, private val force: Force, enemy: Force) {
    val groups: List<Group> = force.units.filter { (card, count) -> count > 0 && field.fights(card) }
        .map { (card, count) -> Group(card, count, force.texts[card].orEmpty()) }
        .sortedWith(compareBy(lossOrder) { it.card })

    /** In reach but not in the fight: they roll for their abilities and cannot be lost. */
    private val support = force.units.filter { (card, count) -> count > 0 && !field.fights(card) }

    val effects = force.effects
    private val enemyEffects = enemy.effects

    private val states = ArrayList<IntArray>()
    private val ids = HashMap<List<Int>, Int>()
    val full: Int = number(IntArray(groups.size * 2) { if (it % 2 == 0) groups[it / 2].size else 0 })

    private fun number(state: IntArray): Int = ids.getOrPut(state.asList()) {
        states += state
        states.lastIndex
    }

    private fun IntArray.whole(group: Int) = this[group * 2]
    private fun IntArray.damaged(group: Int) = this[group * 2 + 1]
    private fun IntArray.count(group: Int) = whole(group) + damaged(group)

    fun count(state: Int, group: Int): Int = states[state].count(group)
    fun isEmpty(state: Int): Boolean = states[state].all { it == 0 }
    fun bigShips(state: Int): Int = groups.indices.sumOf { if (groups[it].isShipOfTheLine) count(state, it) else 0 }

    private val Group.isShipOfTheLine get() = card.isShip && !isFighter

    /** The units standing in [state], in and out of the fight, with their number. */
    private fun standing(state: Int): Map<UnitProfile, Int> =
        groups.indices.associate { groups[it].card to count(state, it) }.filterValues { it > 0 } + support

    fun standingTexts(state: Int): List<CombatEffect> = standing(state).keys.flatMap { force.texts[it].orEmpty() }

    /** This side's effect for the whole force. */
    inline fun <reified E : CombatEffect> effect(): E? = effects.firstNotNullOfOrNull { it.effect as? E }

    /** Whether a unit standing in [state] carries such an effect. */
    inline fun <reified E : CombatEffect> text(state: Int, fits: (E) -> Boolean): Boolean =
        standingTexts(state).any { it is E && fits(it) }

    // Rolling

    private val combatCache = HashMap<Triple<Int, Boolean, Int>, Volley>()
    private val abilityCache = HashMap<Pair<Int, RollType>, Volley>()
    private val countsTargets = groups.any { it.card.combat?.dice == Dice.PerOpponentNonFighterShip }

    /** Combat rolls. [targets] is how many non-fighter ships the enemy has. */
    fun combatVolley(state: Int, firstRound: Boolean, targets: Int): Volley =
        combatCache.getOrPut(Triple(state, firstRound, if (countsTargets) targets else 0)) {
            rollCombat(state, firstRound, targets)
        }

    private fun rollCombat(state: Int, firstRound: Boolean, targets: Int): Volley {
        val texts = standingTexts(state)
        val heavyFire = texts.firstNotNullOfOrNull { it as? CombatEffect.RestrictAssignment }
        val rollers = groups.mapIndexedNotNull { index, group ->
            val roll = group.card.combat
            val count = count(state, index)
            if (roll == null || count == 0) return@mapIndexedNotNull null
            val printed = when (val dice = roll.dice) {
                is Dice.Fixed -> dice.count
                Dice.PerOpponentNonFighterShip -> targets
            }
            val extra = texts.count { it is CombatEffect.ExtraDice && group.card.type == UnitType.Mech }
            Roller(
                count = count,
                dice = printed + extra,
                hitsOn = roll.hitsOn,
                bonus = force.bonus + bonus(RollType.Combat, group.card, firstRound) + textBonus(group, texts),
                critical = group.texts.firstNotNullOfOrNull { it as? CombatEffect.ExtraHits }?.let(::critical),
                heavy = heavyFire != null && (heavyFire in group.texts || group.card.type.selector in heavyFire.units),
            )
        }
        val reroll = force.reroll || rerolls(RollType.Combat, firstRound)
        return volley(rollers, RollType.Combat, firstRound, reroll) { it.multiplied(multiplier(RollType.Combat)) }
    }

    private fun critical(effect: CombatEffect.ExtraHits) =
        Critical(checkNotNull(effect.perNaturalDieAtLeast), effect.value.fixed)

    /** What standing units add to the combat rolls of [group]. */
    private fun textBonus(group: Group, texts: List<CombatEffect>): Int {
        val others = texts.filterIsInstance<CombatEffect.RollModifier>()
            .filter { UnitSelector.OwnOtherShips in it.units && it !in group.texts }
        val shielded = group.card.type == UnitType.Infantry &&
            texts.any { it is CombatEffect.IgnoreAbility && it.ability == UnitAbility.Fragile }
        val fragile = if (shielded) modifiers(effects).filter { it.isFragile }.sumOf { it.value.fixed } else 0
        return others.sumOf { it.value.fixed } - fragile
    }

    /** The only standing penalty a side has on its own combat rolls. */
    private val CombatEffect.RollModifier.isFragile get() =
        target == EffectTarget.Self && RollType.Combat in rolls && value.fixed < 0

    /** Barrage, space cannon or bombardment by every standing unit [mayFire] lets through. Asked the same way each time. */
    fun abilityVolley(
        state: Int,
        kind: RollType,
        change: (DoubleArray) -> DoubleArray = { it },
        mayFire: (UnitProfile) -> Boolean = { true },
    ): Volley = abilityCache.getOrPut(state to kind) { rollAbility(state, kind, change, mayFire) }

    private fun rollAbility(
        state: Int,
        kind: RollType,
        change: (DoubleArray) -> DoubleArray,
        mayFire: (UnitProfile) -> Boolean,
    ): Volley {
        val heavy =
            kind == RollType.SpaceCannon && field == Battlefield.Space &&
                effect<CombatEffect.RestrictAssignment>() != null
        val rollers = standing(state).filterKeys(mayFire).mapNotNull { (card, count) ->
            card.ability(kind)?.let { Roller(count, it.dice, it.hitsOn, bonus(kind, card, false), null, heavy) }
        }
        return volley(rollers, kind, firstRound = false, rerolls(kind, false)) {
            change(it.multiplied(multiplier(kind)))
        }
    }

    /** Dice rolled by single ships outside the rounds, at their combat value (Mentak's Ambush). */
    fun ambushVolley(state: Int): Volley {
        val ambush = effect<CombatEffect.RollForHits>() ?: return Volley.none
        return ambushCache.getOrPut(state) { rollAmbush(state, ambush) }
    }

    private val ambushCache = HashMap<Int, Volley>()

    private fun rollAmbush(state: Int, ambush: CombatEffect.RollForHits): Volley {
        val values = groups.indices.filter { groups[it].card.type.selector in ambush.units }
            .flatMap { group -> List(count(state, group)) { checkNotNull(groups[group].card.combat).hitsOn } }
        val hits = values.sorted().take(ambush.maxUnits ?: values.size)
            .fold(certain) { sum, hitsOn -> sum * die(hitsOn, bonus = 0, reroll = false) }
        return Volley.of(hits, certain)
    }

    private class Roller(
        val count: Int,
        val dice: Int,
        val hitsOn: Int,
        val bonus: Int,
        val critical: Critical?,
        val heavy: Boolean,
    )

    private fun volley(
        rollers: List<Roller>,
        kind: RollType,
        firstRound: Boolean,
        reroll: Boolean,
        change: (DoubleArray) -> DoubleArray,
    ): Volley {
        var free = certain
        var heavy = certain
        fun roll(roller: Roller, dice: Int) {
            val die = die(roller.hitsOn, roller.bonus, reroll, roller.critical)
            repeat(dice) { if (roller.heavy) heavy *= die else free *= die }
        }
        rollers.forEach { roll(it, it.count * it.dice) }
        // An extra die goes to the unit most likely to hit.
        rollers.minByOrNull { it.hitsOn - it.bonus }?.let { best -> roll(best, extraDice(kind, firstRound)) }
        return Volley.of(change(free), change(heavy))
    }

    private fun active(firstRound: Boolean) = effects.filter { firstRound || !it.firstRound }.map { it.effect }

    private fun extraDice(kind: RollType, firstRound: Boolean) =
        active(firstRound).filterIsInstance<CombatEffect.ExtraDice>().filter { kind in it.rolls }
            .sumOf { it.value.fixed }

    private fun rerolls(kind: RollType, firstRound: Boolean) =
        active(firstRound).any { it is CombatEffect.Reroll && kind in it.rolls }

    private fun multiplier(kind: RollType) =
        active(firstRound = false).filterIsInstance<CombatEffect.MultiplyHits>().filter { kind in it.rolls }
            .fold(1) { all, it -> all * it.value.fixed }

    private fun modifiers(from: List<Active>) = from.mapNotNull { it.effect as? CombatEffect.RollModifier }

    private fun bonus(kind: RollType, card: UnitProfile, firstRound: Boolean): Int {
        fun sum(from: List<Active>, target: EffectTarget) = modifiers(from.filter { firstRound || !it.firstRound })
            .filter { it.target == target && kind in it.rolls && it.covers(card) }
            .sumOf { it.value.fixed }
        return sum(effects, EffectTarget.Self) + sum(enemyEffects, EffectTarget.Opponent)
    }

    private fun CombatEffect.RollModifier.covers(card: UnitProfile) =
        units.isEmpty() || card.type.selector in units || (UnitSelector.Ships in units && card.isShip)

    // Losing

    private val hitCache = HashMap<Long, Int>()

    /** The state after [hits] have been assigned. */
    fun hit(state: Int, hits: Hits, how: Assignment): Int {
        if (hits.total == 0) return state
        val key =
            (((state.toLong() shl 12) or hits.free.toLong()) shl 12 or hits.heavy.toLong()) shl 2 or
                how.ordinal.toLong()
        return hitCache.getOrPut(key) { number(assign(states[state].copyOf(), hits, how)) }
    }

    private fun assign(fleet: IntArray, hits: Hits, how: Assignment): IntArray {
        if (how == Assignment.Barrage || how == Assignment.RaidingBarrage) {
            val left = groups.indices.filter {
                groups[it].isFighter
            }.fold(hits.total) { h, group -> fleet.lose(group, h) }
            if (how == Assignment.RaidingBarrage) {
                groups.indices.reversed().fold(left) { h, group -> h - fleet.damage(group, h) }
            }
            return fleet
        }
        var heavy = hits.heavy
        var free = hits.free
        if (how == Assignment.Sustain) {
            for (group in groups.indices.reversed()) {
                val uses = fleet.damage(group, (heavy + free + cancels - 1) / cancels)
                val cancelled = minOf(uses * cancels, heavy + free)
                val fromHeavy = minOf(cancelled, heavy)
                heavy -= fromHeavy
                free -= cancelled - fromHeavy
            }
        }
        heavy = groups.indices.filter { !groups[it].isFighter }.fold(heavy) { h, group -> fleet.lose(group, h) }
        groups.indices.fold(heavy + free) { h, group -> fleet.lose(group, h) }
        return fleet
    }

    /** Hits that one use of Sustain Damage cancels. */
    private val cancels = effect<CombatEffect.SustainCancels>()?.value?.fixed ?: 1

    /** Damages up to [most] whole units and returns how many. */
    private fun IntArray.damage(group: Int, most: Int): Int {
        if (!groups[group].sustains) return 0
        val uses = minOf(most, whole(group))
        this[group * 2] -= uses
        this[group * 2 + 1] += uses
        return uses
    }

    /** Removes up to [hits] units, damaged ones first, and returns the hits left over. */
    private fun IntArray.lose(group: Int, hits: Int): Int {
        val damaged = minOf(hits, damaged(group))
        val whole = minOf(hits - damaged, whole(group))
        this[group * 2 + 1] -= damaged
        this[group * 2] -= whole
        return hits - damaged - whole
    }

    /** One non-fighter ship is destroyed, which cannot be sustained. */
    fun loseBigShip(state: Int): Int {
        val group = groups.indices.firstOrNull { groups[it].isShipOfTheLine && count(state, it) > 0 } ?: return state
        return number(states[state].copyOf().also { it.lose(group, 1) })
    }

    // Between the rolls

    private fun hasText(fits: (CombatEffect) -> Boolean) = force.texts.values.any { it.any(fits) }
    private val selfRepairs = field == Battlefield.Space && hasText { it is CombatEffect.Repair }
    private val throwsBack = field == Battlefield.Ground && hasText { it is CombatEffect.ProduceHits }
    private val explosive = field == Battlefield.Space && hasText { it.takesEveryShip }
    private val forbids = hasText { it is CombatEffect.PreventUse && it.forbidsSustain }

    private val CombatEffect.takesEveryShip get() = this is CombatEffect.DestroyUnit && target == EffectTarget.Both
    private val CombatEffect.PreventUse.forbidsSustain get() = UnitAbility.SustainDamage in ability

    /** Units that repair themselves as a space round starts. */
    fun startRound(state: Int): Int {
        if (!selfRepairs) return state
        val repairing = groups.indices.filter { group ->
            groups[group].texts.any { it is CombatEffect.Repair } && states[state].damaged(group) > 0
        }
        if (repairing.isEmpty()) return state
        return number(
            states[state].copyOf().also { fleet ->
                repairing.forEach { fleet.repair(it, fleet.damaged(it)) }
            },
        )
    }

    /** Duranium Armor: one unit that was damaged [before] the round and did not sustain in it. */
    fun repairAfter(before: Int, after: Int): Int {
        val repairs = effect<CombatEffect.Repair>()?.value?.fixed ?: return after
        val old = states[before]
        val new = states[after]
        val group = groups.indices.lastOrNull { group ->
            val lost = old.count(group) - new.count(group)
            minOf(new.damaged(group), old.damaged(group) - lost) > 0
        } ?: return after
        return number(new.copyOf().also { it.repair(group, repairs) })
    }

    private fun IntArray.repair(group: Int, count: Int) {
        this[group * 2] += count
        this[group * 2 + 1] -= count
    }

    /** Hits thrown back by units that sustained between two states of one assignment. */
    fun hitsBack(before: Int, after: Int): Int {
        if (!throwsBack || before == after) return 0
        return groups.indices.sumOf { group ->
            val text = groups[group].texts.firstNotNullOfOrNull { it as? CombatEffect.ProduceHits }
            if (text == null) 0 else (states[before].whole(group) - states[after].whole(group)) * text.value.fixed
        }
    }

    /** A unit whose loss takes every ship with it was lost. */
    fun explodes(before: Int, after: Int): Boolean = explosive && before != after && groups.indices.any { group ->
        count(after, group) < count(before, group) &&
            groups[group].texts.any { it.takesEveryShip }
    }

    val nothing: Int by lazy { number(IntArray(groups.size * 2)) }

    /** Whether a unit in [state] keeps the enemy from sustaining. */
    fun forbidsSustain(state: Int) =
        forbids && forbidCache.getOrPut(state) { text<CombatEffect.PreventUse>(state) { it.forbidsSustain } }

    private val forbidCache = HashMap<Int, Boolean>()

    // Shields

    /** Whether a unit standing in [state] has a Planetary Shield that [enemy] cannot remove. */
    fun isShielded(state: Int, enemy: Corps, enemyState: Int): Boolean {
        val ignored = enemy.effect<CombatEffect.IgnoreAbility>() != null ||
            enemy.text<CombatEffect.RemoveAbility>(enemyState) { UnitAbility.PlanetaryShield in it.ability }
        return !ignored &&
            standing(state).keys.any {
                it.abilities.planetaryShield && !enemy.disables(it, UnitAbility.PlanetaryShield)
            }
    }

    /** Whether this side has switched off [ability] on the enemy's [card]. */
    fun disables(card: UnitProfile, ability: UnitAbility) = effects.any { (effect) ->
        effect is CombatEffect.RemoveAbility && effect.target == EffectTarget.Opponent && ability in effect.ability &&
            card.type.selector in effect.units
    }
}

/** The number itself. The effects the engine plays all have one written out. */
internal val Amount.fixed: Int get() = when (this) {
    is Amount.Fixed -> value
    is Amount.Variable -> error("no fixed amount: $rule")
}

/** The effects' word for units of this type, where they have one. */
private val UnitType.selector: UnitSelector? get() = when (this) {
    UnitType.Cruiser -> UnitSelector.Cruiser
    UnitType.Destroyer -> UnitSelector.Destroyer
    UnitType.Dreadnought -> UnitSelector.Dreadnought
    UnitType.Fighter -> UnitSelector.Fighter
    UnitType.WarSun -> UnitSelector.WarSun
    UnitType.Infantry -> UnitSelector.Infantry
    UnitType.Mech -> UnitSelector.Mech
    UnitType.Pds -> UnitSelector.Pds
    UnitType.Carrier, UnitType.Flagship, UnitType.SpaceDock -> null
}

internal fun Battlefield.fights(card: UnitProfile) = if (this == Battlefield.Space) card.isShip else card.isGroundForce

/** The roll of a unit ability; combat rolls are not one. */
internal fun UnitProfile.ability(kind: RollType): AbilityRoll? = when (kind) {
    RollType.Combat -> null
    RollType.AntiFighterBarrage -> abilities.antiFighterBarrage
    RollType.SpaceCannon -> abilities.spaceCannon
    RollType.Bombardment -> abilities.bombardment
}

/** Neutral ships are lost by their place on the neutral units' card, lowest first, whatever their dice. */
private val neutralCard = listOf(
    UnitType.Fighter,
    UnitType.Destroyer,
    UnitType.Cruiser,
    UnitType.Carrier,
    UnitType.Dreadnought,
    UnitType.WarSun,
    UnitType.Flagship,
)

/** Fighters and infantry go first, flagships and war suns last, and between them the weakest dice, then the cheapest. */
internal val lossOrder = compareBy<UnitProfile>(
    { card -> if (card.factionId?.value == "neutral") neutralCard.indexOf(card.type) else 0 },
    { card ->
        when (card.type) {
            UnitType.Fighter, UnitType.Infantry -> 0
            UnitType.Flagship, UnitType.WarSun -> 2
            else -> 1
        }
    },
    { card -> card.combat?.let { ((it.dice as? Dice.Fixed)?.count ?: 0) * (11 - it.hitsOn) } ?: 0 },
    { card -> card.cost ?: 0 },
)
