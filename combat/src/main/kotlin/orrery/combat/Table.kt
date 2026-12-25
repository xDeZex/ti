package orrery.combat

import orrery.catalog.Amount
import orrery.catalog.Catalog
import orrery.catalog.CombatEffect
import orrery.catalog.CombatModifier
import orrery.catalog.CombatModifierId
import orrery.catalog.ModifierKind
import orrery.catalog.UnitForm
import orrery.catalog.UnitProfile
import orrery.catalog.UnitType

// What the galactic events and laws of one table change in a fight. The catalog is rewritten, so that the odds, a
// battle and the list of what is left out all read the same.

/** The laws that change what a unit card says. */
val unitLaws: Set<String> = setOf(SCHEMATICS, ARTICLES)

/** The laws whose effect stays listed as not counted while they are in play, and not otherwise. */
private val listedLaws = setOf("conventions", "crown_of_thalnos")

private const val SCHEMATICS = "schematics"
private const val ARTICLES = "articles_war"
private const val COSMIC = "cosmic_phenomenae"
private const val ABANDONED = "cowabunga"
private const val WILD = "wild_wild_galaxy"
private const val FIGHTERS = "age_fighters"

/** So many that no salvo has more. */
private const val EVERY_HIT = 99

/** The catalog of a table with these galactic [events] and [laws] in play, by their ids. */
fun Catalog.under(events: Set<String>, laws: Set<String>): Catalog {
    var cards = units
    if (SCHEMATICS in laws) cards = cards.map(::publicized)
    if (ARTICLES in laws) cards = disarmed(cards)
    if (FIGHTERS in events) cards = upgradedFighters(cards)
    val silenced = if (ARTICLES in laws) {
        units.filter { it.type == UnitType.Mech }.map { it.id.value }.toSet() + "naaz_mech_flip"
    } else {
        emptySet()
    }
    return Catalog(
        strategyCards = strategyCards,
        factions = factions,
        technologies = technologies,
        units = cards,
        objectives = objectives,
        planets = planets,
        systems = systems,
        vpSources = vpSources,
        combatModifiers = combatModifiers
            .filterNot { it.kind == ModifierKind.UnitAbility && it.id.value in silenced }
            .map { it.at(this, events, laws) },
        agendas = agendas,
        relics = relics,
        breakthroughs = breakthroughs,
        galacticEvents = galacticEvents,
        mapLayouts = mapLayouts,
        expeditionSlices = expeditionSlices,
        tableWide = if (ABANDONED in events) setOf(CombatModifierId(ABANDONED)) else emptySet(),
    )
}

/** This modifier as it is at such a table. */
private fun CombatModifier.at(catalog: Catalog, events: Set<String>, laws: Set<String>): CombatModifier {
    val id = id.value
    return when {
        kind == ModifierKind.GalacticEvent && id !in events -> uncounted()

        id == ABANDONED -> uncounted()

        id == COSMIC -> copy(summary = "Fighters that are not upgraded sit out a combat in an asteroid field.")

        id == WILD -> copy(
            summary = "Direct Hit on mechs, Shields Holding on a planet and Skilled Retreat are followed by hand.",
        )

        id == SCHEMATICS || id == ARTICLES -> uncounted()

        id in listedLaws && id !in laws -> uncounted()

        id == "nebula" && COSMIC in events -> {
            val stronger = catalog.combatModifiers.single { it.id.value == COSMIC }.effects
                .filterIsInstance<CombatEffect.RollModifier>().single().value
            copy(name = "$name +${(stronger as Amount.Fixed).value}", effects = effects.raisedTo(stronger))
        }

        id == "mb" && WILD in events -> copy(
            name = name.replace("Boost", "Boost +2"),
            effects = effects.raisedTo(Amount.Fixed(2)),
        )

        id == "mjets" && WILD in events -> copy(
            effects = effects.map {
                if (it is CombatEffect.CancelHits) it.copy(value = Amount.Fixed(EVERY_HIT)) else it
            },
        )

        else -> this
    }
}

private fun CombatModifier.uncounted() = copy(inCombatCalculator = false)

private fun List<CombatEffect>.raisedTo(value: Amount) =
    map { if (it is CombatEffect.RollModifier) it.copy(value = value) else it }

private fun publicized(card: UnitProfile) = if (card.type == UnitType.WarSun) {
    card.copy(abilities = card.abilities.copy(sustainDamage = false))
} else {
    card
}

/** Mechs keep Sustain Damage and nothing else that is printed on them, so none of them turns into a ship. */
private fun disarmed(cards: List<UnitProfile>): List<UnitProfile> {
    val (ships, rest) = cards.partition { it.type == UnitType.Mech && it.form == UnitForm.Space }
    val flipped = ships.map { it.factionId }.toSet()
    return rest.map { card ->
        if (card.type != UnitType.Mech) {
            card
        } else {
            card.copy(
                form = card.form.takeUnless { it == UnitForm.Ground && card.factionId in flipped },
                abilities = card.abilities.copy(
                    spaceCannon = null,
                    antiFighterBarrage = null,
                    bombardment = null,
                    planetaryShield = false,
                    deploy = false,
                ),
            )
        }
    }
}

/** Everybody's fighters are the upgraded ones, so there is nothing left to upgrade. */
private fun upgradedFighters(cards: List<UnitProfile>): List<UnitProfile> {
    val basic = cards.filter { it.type == UnitType.Fighter }.mapNotNull { it.upgradesFrom }.toSet()
    return cards.filterNot { it.id in basic }
        .map { if (it.upgradesFrom in basic) it.copy(upgradesFrom = null) else it }
}
