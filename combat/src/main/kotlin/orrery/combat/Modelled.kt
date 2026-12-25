package orrery.combat

import orrery.catalog.Catalog
import orrery.catalog.CombatEffect
import orrery.catalog.CombatModifier
import orrery.catalog.CombatScope
import orrery.catalog.FactionId
import orrery.catalog.ModifierKind
import orrery.catalog.ModifierOwner
import orrery.catalog.UnitProfile
import orrery.catalog.UnitType

// Which of the catalog's modifiers the engine plays. What they do is read from the catalog's effects.

private val factionPassives = setOf("fragile", "unrelenting", "ambush", "raid_formation", "harrow")

private val unitTexts = setOf(
    "warsun", "letnev_flagship", "jolnar_flagship", "jolnar_mech", "l1z1x_flagship", "sardakk_flagship", "sardakk_mech",
    "naaz_flagship", "mentak_flagship", "mentak_mech", "yin_flagship", "argent_flagship",
)

/** Printed values that need no text: the catalog's unit card says it all. */
private val unitFacts = setOf("winnu_flagship", "naaz_mech_flip", "titans_pds")

/** Offered as a choice, in this order. */
private val choices = listOf(
    "nebula", "prophecy", "winnucommander",
    "amd", "ps", "gls", "asc", "da", "x89c4", "nes", "l4", "vpw", "sc", "munitions",
    "argentcommander", "jolnarcommander", "l1z1xcommander", "letnevagent", "solagent",
    "mb", "f_prototype", "fire_team", "tekklar", "mjets", "disable", "bunker", "mentakbt",
)

/** Played for one round; the engine takes the first. */
internal val spentInFirstRound = setOf("mb", "f_prototype", "fire_team", "sc", "letnevagent", "solagent")

private val attackerOnly = setOf("harrow", "l4", "l1z1xcommander", "disable")
private val defenderOnly = setOf("nebula", "bunker")

/** Against space cannon, which on the ground fire only at who lands. */
private val landingOnly = setOf("amd", "mjets")

/** Agents that their owner can use on the units of any player, also from outside the fight. */
private val agentsForAnyone =
    setOf("letnevagent", "solagent", "titansagent", "nomadagentthundarian", "yinagent", "bastionagent")

fun isSpentInFirstRound(modifier: CombatModifier): Boolean = modifier.id.value in spentInFirstRound

private fun Catalog.modifiers(ids: Collection<String>): List<CombatModifier> {
    val byId = combatModifiers.associateBy { it.id.value }
    return ids.map { checkNotNull(byId[it]) { "no combat modifier $it" } }
}

private fun CombatScope.covers(field: Battlefield) = when (this) {
    CombatScope.Space -> field == Battlefield.Space
    CombatScope.Ground -> field == Battlefield.Ground
    CombatScope.Both -> true
}

private fun CombatModifier.appliesTo(field: Battlefield, side: Side) = scope.covers(field) &&
    id.value !in (if (side == Side.Attacker) defenderOnly else attackerOnly) &&
    (field == Battlefield.Space || side == Side.Attacker || id.value !in landingOnly)

/**
 * What a person can switch on for one side. Another faction's own technologies and leaders are not
 * offered, but for the agents that work on anybody's units. Nobody plays the promissory note of their own faction.
 */
fun Catalog.choices(field: Battlefield, side: Side, faction: FactionId?): List<CombatModifier> =
    modifiers(choices).filter { it.appliesTo(field, side) && it.isFor(faction) }

/** Faction abilities that always work, and what the table has on everybody. */
internal fun Catalog.passives(field: Battlefield, side: Side, faction: FactionId?): List<CombatModifier> =
    modifiers(factionPassives).filter {
        it.appliesTo(field, side) && it.owner is ModifierOwner.OfFaction &&
            it.isFor(faction)
    } + combatModifiers.filter { it.id in tableWide && it.appliesTo(field, side) }

private fun CombatModifier.isFor(faction: FactionId?) = when {
    kind == ModifierKind.PromissoryNote -> !isOf(faction)
    id.value in agentsForAnyone -> true
    else -> isOf(faction)
}

private fun CombatModifier.isOf(faction: FactionId?) = when (val owner = owner) {
    is ModifierOwner.OfFaction -> owner.faction == faction

    // The id that the units of all three variants carry.
    ModifierOwner.Keleres -> faction?.value == "keleres"

    ModifierOwner.Anyone, ModifierOwner.Everyone, ModifierOwner.Law, ModifierOwner.Elected,
    ModifierOwner.Defender,
    -> true
}

/** The text of a unit, as far as the engine plays it. */
internal fun Catalog.texts(card: UnitProfile): List<CombatEffect> = textModifiers(card).flatMap { it.effects }

private fun Catalog.textModifiers(card: UnitProfile) =
    combatModifiers.filter { it.id.value in unitTexts && it.isTextOf(card) }

/** The unit texts of [card] that the engine plays on [field]. */
internal fun Catalog.textModifiers(card: UnitProfile, field: Battlefield) =
    textModifiers(card).filter { it.scope.covers(field) }

private fun CombatModifier.isTextOf(card: UnitProfile) =
    id.value == card.id.value || (id.value == "warsun" && card.type == UnitType.WarSun)

/** What could change this fight and the engine leaves out. */
fun Catalog.notModelled(matchup: Matchup): List<CombatModifier> {
    val modelled = factionPassives + unitTexts + unitFacts + choices
    val factions = listOf(matchup.attacker.faction, matchup.defender.faction)
    return combatModifiers.filter {
        it.current && it.inCombatCalculator && it.id.value !in modelled &&
            it.scope.covers(matchup.field) && factions.any(it::isFor)
    }
}

/** Every faction that has units of its own, with its name, in alphabetical order. */
fun Catalog.combatFactions(): Map<FactionId?, String> = units.mapNotNull { it.factionId }.distinct()
    .associateWith { id ->
        val own = units.filter { it.factionId == id }.map { it.id }
        // The three Keleres variants share their units; neutral units belong to nobody.
        factions.firstOrNull { it.factionUnits.any(own::contains) }
            ?.name?.removePrefix("The ")?.substringBefore(" - ") ?: "Neutral units"
    }
    .entries.sortedBy { it.value }.associate { (id, name) -> id to name }
