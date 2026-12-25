package orrery.combat

import kotlinx.serialization.Serializable
import orrery.catalog.Catalog
import orrery.catalog.CombatEffect
import orrery.catalog.CombatModifierId
import orrery.catalog.FactionId
import orrery.catalog.RollType
import orrery.catalog.UnitForm
import orrery.catalog.UnitProfile
import orrery.catalog.UnitType

/** What a person has put on one side. [bonus] and [reroll] are for combat rolls. */
@Serializable
data class Party(
    val faction: FactionId? = null,
    val counts: Map<UnitType, Int> = emptyMap(),
    val upgraded: Set<UnitType> = emptySet(),
    val modifiers: Set<CombatModifierId> = emptySet(),
    val bonus: Int = 0,
    val reroll: Boolean = false,
    /** How many of a kind come in damaged. A battle that is played out starts with them; the odds take them as whole. */
    val damaged: Map<UnitType, Int> = emptyMap(),
    /** What must be known to say who loses fighters and ground forces for want of room. Null until somebody says. */
    val cargo: Cargo? = null,
    /** Who plays it where [faction] does not say, by a number that means nothing to the fight. */
    val player: Int? = null,
) {
    fun count(type: UnitType): Int = counts[type] ?: 0

    fun with(type: UnitType, count: Int): Party = copy(counts = counts + (type to count))
}

/**
 * What a side has in the space area beside its ships: ground forces that they carry, and whether an own space dock is
 * in the system. Mechs need a faction, as flagships do. Only a battle that is played out asks; the odds do not count it.
 */
@Serializable
data class Cargo(val infantry: Int = 0, val mechs: Int = 0, val spaceDock: Boolean = false)

/** Two sides about to fight. The attacker is the active player. [rounds] stops the fight after that many. */
@Serializable
data class Matchup(
    val field: Battlefield = Battlefield.Space,
    val attacker: Party = Party(),
    val defender: Party = Party(),
    val rounds: Int? = null,
) {
    fun party(side: Side) = if (side == Side.Attacker) attacker else defender

    fun with(side: Side, party: Party) = if (side == Side.Attacker) copy(attacker = party) else copy(defender = party)

    fun swapped() = copy(attacker = defender, defender = attacker)

    /** Null until the attacker has a unit that can win the fight and the defender has any that takes part. */
    fun odds(catalog: Catalog): Odds? {
        val attackers = catalog.force(this, Side.Attacker)
        val defenders = catalog.force(this, Side.Defender)
        val ready = attackers.units.keys.any(field::fights) && defenders.units.isNotEmpty()
        val odds = if (ready) odds(field, attackers, defenders, rounds) else return null
        // Structures alone keep their planet from an attacker who has nobody left.
        val holds = field == Battlefield.Ground && defenders.units.keys.none(field::fights)
        return if (holds) odds.copy(draw = 0.0, lose = odds.lose + odds.draw) else odds
    }
}

/** The version of a [type] that [party] fields, or null when its faction must be known first. */
fun Catalog.card(party: Party, type: UnitType, field: Battlefield): UnitProfile? {
    val versions = units.filter {
        it.type == type && it.current && (it.form == null || it.form == field.form) &&
            (it.factionId == null || it.factionId == party.faction)
    }
    val basic = versions.filter { it.upgradesFrom == null }.maxByOrNull { if (it.factionId == null) 0 else 1 }
    val upgrade = versions.firstOrNull { basic != null && it.upgradesFrom == basic.id }
    val fielded = if (type in party.upgraded && upgrade != null) upgrade else basic
    return replacement(party, fielded, versions) ?: fielded
}

/** The one of [versions] that a modifier of [party] puts in the place of [card]. */
private fun Catalog.replacement(party: Party, card: UnitProfile?, versions: List<UnitProfile>): UnitProfile? {
    val swaps = combatModifiers.filter { it.id in party.modifiers }.flatMap { it.effects }
        .filterIsInstance<CombatEffect.ReplaceUnit>()
    val id = swaps.firstOrNull { it.unit.unit == card?.id }?.replacement?.unit
    return versions.firstOrNull { it.id == id }
}

private val Battlefield.form get() = if (this == Battlefield.Space) UnitForm.Space else UnitForm.Ground

/** Whether [type] has an upgrade for [party]. */
fun Catalog.canUpgrade(party: Party, type: UnitType, field: Battlefield): Boolean =
    card(party.copy(upgraded = setOf(type)), type, field)?.upgradesFrom != null

/**
 * What a [card] on [side] hits on in a [roll] before anything is chosen or stands beside it: its printed value with
 * what the factions always add or take away. Null where it has no such dice.
 */
fun Catalog.hitsOn(matchup: Matchup, side: Side, card: UnitProfile, roll: RollType): Int? {
    fun bare(of: Side) = powers(matchup.with(of, matchup.party(of).copy(modifiers = emptySet())), of, emptyList())
    val gunnery = Gunnery(matchup.field, bare(side), bare(side.enemy), combatBonus = 0, combatReroll = false)
    val shot = if (roll == RollType.Combat) {
        gunnery.combat(card, emptyList(), firstRound = false, targets = 0)
    } else {
        gunnery.ability(card, roll)
    }
    return shot?.needs
}

/** How many of its [type] can come in damaged for [party]: all, if they can sustain damage. */
fun Catalog.mostDamaged(party: Party, type: UnitType, field: Battlefield): Int =
    if (card(party, type, field)?.abilities?.sustainDamage == true) party.count(type) else 0

/** Whether [card] can matter on [side]: it fights, or it shoots, shields or helps from beside the fight. */
fun Catalog.takesPart(card: UnitProfile, field: Battlefield, side: Side): Boolean = when {
    field == Battlefield.Space -> card.isShip || card.abilities.spaceCannon != null

    // Structures cannot land.
    side == Side.Attacker && card.isStructure -> false

    card.isGroundForce || texts(card).any { it is CombatEffect.ExtraDice } -> true

    side == Side.Attacker -> card.isShip && card.abilities.bombardment != null

    else -> card.isStructure && (card.abilities.spaceCannon != null || card.abilities.planetaryShield)
}

/** Whether [card] can be among the units of [side] that fight. */
fun Catalog.canFight(card: UnitProfile, field: Battlefield, side: Side): Boolean =
    field.fights(card) && takesPart(card, field, side)

internal fun Catalog.force(matchup: Matchup, side: Side): Force {
    val party = matchup.party(side)
    val field = matchup.field
    val units = party.counts.filterValues { it > 0 }.mapNotNull { (type, count) ->
        card(party, type, field)?.takeIf { takesPart(it, field, side) }?.let { it to count }
    }.toMap()
    return Force(units, powers(matchup, side, units.keys), party.bonus, party.reroll)
}

/** What [side] has on this battlefield: its faction's abilities, what was chosen, and the texts of its [cards]. */
internal fun Catalog.powers(matchup: Matchup, side: Side, cards: Collection<UnitProfile>): Powers {
    val party = matchup.party(side)
    val chosen = choices(matchup.field, side, party.faction).filter { it.id in party.modifiers }
    return Powers(
        effects = (passives(matchup.field, side, party.faction) + chosen).flatMap { modifier ->
            val enemy = matchup.party(side.enemy)
            modifier.effects.filter { it.opponent == null || it.opponent == enemy.faction }
                .map { Active(it, firstRound = modifier.spentInFirstRound) }
        },
        texts = cards.associate { it.id to texts(it) }.filterValues { it.isNotEmpty() },
    )
}

/** The only faction that a change to rolls works against, or null for any. */
private val CombatEffect.opponent: FactionId?
    get() = (this as? CombatEffect.RollModifier)?.condition?.opponent
