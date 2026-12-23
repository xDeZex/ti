package orrery.catalog.reference

import orrery.catalog.Catalog

/** Everything that can be looked up. */
fun Catalog.referenceEntries(): List<Entry> = listOf(
    strategyCards.map { it.entry() },
    factionEntries(),
    technologyEntries(),
    unitEntries(),
    objectiveEntries(),
    planetEntries(),
    agendaEntries(),
    relicEntries(),
    breakthroughEntries(),
    galacticEventEntries(),
).flatten()
