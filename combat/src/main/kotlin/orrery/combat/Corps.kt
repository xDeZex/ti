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

/** The numbers a state has for each group: whole units, damaged ones, and which of those were spent early. */
private const val PER_GROUP = 3

/**
 * One side in battle. Its groups stand in the order they are lost. A state says how many of each group are whole and
 * how many are damaged; states are numbered as they are met, and [full] is the first.
 */
internal class Corps(private val field: Battlefield, private val force: Force, enemy: Force) {
    val groups: List<Group> = force.units.filter { (card, count) -> count > 0 && field.fights(card) }
        .map { (card, count) -> Group(card, count, force.powers.of(card)) }
        .sortedWith(compareBy(lossOrder) { it.card })

    /** In reach but not in the fight: they roll for their abilities and cannot be lost. */
    private val support = force.units.filter { (card, count) -> count > 0 && !field.fights(card) }

    val effects = force.powers.effects
    private val gunnery = Gunnery(field, force.powers, enemy.powers, force.bonus, force.reroll)

    private val states = ArrayList<IntArray>()
    private val ids = HashMap<List<Int>, Int>()
    val full: Int = number(groups.flatMap { listOf(it.size, 0, 0) }.toIntArray())

    private fun number(state: IntArray): Int = ids.getOrPut(state.asList()) {
        states += state
        states.lastIndex
    }

    private fun IntArray.whole(group: Int) = this[group * PER_GROUP]
    private fun IntArray.damaged(group: Int) = this[group * PER_GROUP + 1]

    /** Those of the damaged that sustained in the first round, but before its combat rolls. */
    private fun IntArray.spent(group: Int) = this[group * PER_GROUP + 2]

    /** With so many more whole and damaged ones. */
    private fun IntArray.change(group: Int, whole: Int, damaged: Int) {
        this[group * PER_GROUP] += whole
        this[group * PER_GROUP + 1] += damaged
        this[group * PER_GROUP + 2] = minOf(spent(group), damaged(group))
    }

    private fun IntArray.count(group: Int) = whole(group) + damaged(group)

    fun count(state: Int, group: Int): Int = states[state].count(group)
    fun isEmpty(state: Int): Boolean = states[state].all { it == 0 }
    fun bigShips(state: Int): Int = groups.indices.sumOf { if (groups[it].isShipOfTheLine) count(state, it) else 0 }

    private val Group.isShipOfTheLine get() = card.isShip && !isFighter

    /** The units standing in [state], in and out of the fight, with their number. */
    private fun standing(state: Int): Map<UnitProfile, Int> =
        groups.indices.associate { groups[it].card to count(state, it) }.filterValues { it > 0 } + support

    fun standingTexts(state: Int): List<CombatEffect> = standing(state).keys.flatMap { force.powers.of(it) }

    /** This side's effect for the whole force. */
    inline fun <reified E : CombatEffect> effect(): E? = force.powers.effect()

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
        val rollers = groups.mapIndexedNotNull { index, group ->
            val count = count(state, index)
            if (count == 0) return@mapIndexedNotNull null
            gunnery.combat(group.card, texts, firstRound, targets)?.let { Roller(count, it) }
        }
        return volley(rollers, RollType.Combat, firstRound) { it.multiplied(gunnery.multiplier(RollType.Combat)) }
    }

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
        val rollers = standing(state).filterKeys(mayFire).mapNotNull { (card, count) ->
            gunnery.ability(card, kind)?.let { Roller(count, it) }
        }
        return volley(rollers, kind, firstRound = false) { change(it.multiplied(gunnery.multiplier(kind))) }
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

    /** [count] units that roll the same. */
    private class Roller(val count: Int, val shot: Shot)

    private fun volley(
        rollers: List<Roller>,
        kind: RollType,
        firstRound: Boolean,
        change: (DoubleArray) -> DoubleArray,
    ): Volley {
        val reroll = gunnery.rerolls(kind, firstRound)
        var free = certain
        var heavy = certain
        fun roll(shot: Shot, dice: Int) {
            val die = die(shot.hitsOn, shot.bonus, reroll, shot.critical)
            repeat(dice) { if (shot.heavy) heavy *= die else free *= die }
        }
        rollers.forEach { roll(it.shot, it.count * it.shot.dice) }
        rollers.best { it.shot.needs }?.let { roll(it.shot, gunnery.extraDice(kind, firstRound)) }
        return Volley.of(change(free), change(heavy))
    }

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
        change(group, whole = -uses, damaged = uses)
        return uses
    }

    /** Removes up to [hits] units, damaged ones first, and returns the hits left over. */
    private fun IntArray.lose(group: Int, hits: Int): Int {
        val damaged = minOf(hits, damaged(group))
        val whole = minOf(hits - damaged, whole(group))
        change(group, whole = -whole, damaged = -damaged)
        return hits - damaged - whole
    }

    /** One non-fighter ship is destroyed, which cannot be sustained. */
    fun loseBigShip(state: Int): Int {
        val group = groups.indices.firstOrNull { groups[it].isShipOfTheLine && count(state, it) > 0 } ?: return state
        return number(states[state].copyOf().also { it.lose(group, 1) })
    }

    // Between the rolls

    private fun hasText(fits: (CombatEffect) -> Boolean) = force.powers.texts.values.any { it.any(fits) }
    private val selfRepairs = field == Battlefield.Space && hasText { it is CombatEffect.Repair }
    private val throwsBack = field == Battlefield.Ground && hasText { it is CombatEffect.ProduceHits }
    private val explosive = field == Battlefield.Space && hasText { it.takesEveryShip }
    private val forbids = hasText { it.forbidsSustain }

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

    private val repairs = effect<CombatEffect.Repair>()?.value?.fixed

    /** [after], where [repairAfter] will know the units that have sustained since [before]. */
    fun sustainedEarly(before: Int, after: Int): Int {
        if (repairs == null || before == after) return after
        val old = states[before]
        val new = states[after].copyOf()
        for (group in groups.indices) {
            new[group * PER_GROUP + 2] = new.damaged(group) - unspent(old, new, group)
        }
        return number(new)
    }

    /** How many damaged units of [old] stand in [new] and have not sustained in this round. The damaged go first. */
    private fun unspent(old: IntArray, new: IntArray, group: Int): Int {
        val lost = old.count(group) - new.count(group)
        return minOf(new.damaged(group), maxOf(old.damaged(group) - old.spent(group) - lost, 0))
    }

    /** Duranium Armor: one unit that was damaged [before] the round and did not sustain in it. */
    fun repairAfter(before: Int, after: Int): Int {
        if (repairs == null) return after
        val old = states[before]
        val new = states[after].copyOf()
        val group = groups.indices.lastOrNull { unspent(old, new, it) > 0 }
        if (group != null) new.repair(group, repairs)
        // In the next round all of them can be repaired.
        groups.indices.forEach { new[it * PER_GROUP + 2] = 0 }
        return number(new)
    }

    private fun IntArray.repair(group: Int, count: Int) {
        change(group, whole = count, damaged = -count)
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

    val nothing: Int by lazy { number(IntArray(groups.size * PER_GROUP)) }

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
internal val UnitType.selector: UnitSelector? get() = when (this) {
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
    RollType.Combat, RollType.Ambush -> null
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
