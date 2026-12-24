package orrery.catalog.reference

import orrery.catalog.Ruleset

/** The entries that are part of a game played under these rules. */
fun Ruleset.referenceKeys(): Set<EntryKey> {
    val factions = factions()
    // A faction's other side is in the box although no seat can choose it.
    val factionIds = factions.map { it.id.value } + factions.mapNotNull { it.flipsTo?.value }

    fun keys(kind: EntryKind, ids: List<String>) = ids.map { EntryKey(kind, it) }

    return (
        keys(EntryKind.StrategyCard, strategyCards().map { it.id.value }) +
            keys(EntryKind.Faction, factionIds) +
            keys(EntryKind.Technology, technologies().map { it.id.value }) +
            keys(EntryKind.Unit, units().map { it.id.value }) +
            keys(EntryKind.Objective, objectives().map { it.id.value }) +
            keys(EntryKind.Planet, planetFaces().map { it.id.value }) +
            keys(EntryKind.Agenda, agendas().map { it.id.value }) +
            keys(EntryKind.Relic, relics().map { it.id.value }) +
            keys(EntryKind.Breakthrough, breakthroughs().map { it.id.value }) +
            keys(EntryKind.GalacticEvent, galacticEvents().map { it.id.value })
        ).toSet()
}
