package orrery.catalog.reference

import orrery.catalog.Catalog
import orrery.catalog.Ruleset

/** Everything that can be looked up. With the [ruleset] of a game a card has the values of the printing used there. */
fun Catalog.referenceEntries(ruleset: Ruleset? = null): List<Entry> = listOf(
    strategyCards.map { it.entry() },
    factionEntries(),
    technologyEntries(),
    unitEntries(),
    objectiveEntries(),
    planetEntries(ruleset),
    agendaEntries(),
    relicEntries(),
    breakthroughEntries(),
    galacticEventEntries(),
).flatten()
