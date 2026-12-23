package orrery.catalog.reference

import orrery.catalog.Box

/** The order here is the order of the unsearched list. */
enum class EntryKind(val label: String) {
    StrategyCard("Strategy cards"),
    Faction("Factions"),
    Technology("Technologies"),
    Unit("Units"),
    Objective("Objectives"),
    Planet("Planets"),
    Agenda("Agendas"),
    Relic("Relics"),
    Breakthrough("Breakthroughs"),
    GalacticEvent("Galactic events"),
}

data class EntryKey(val kind: EntryKind, val id: String)

data class Section(val title: String?, val lines: List<String>)

/** One thing that can be looked up. [subtitle] is the line under the title in the result list. */
data class Entry(
    val kind: EntryKind,
    val id: String,
    val title: String,
    val subtitle: String,
    val box: Box,
    val details: List<Section>,
    /** A printing that a later one replaced. */
    val older: Boolean = false,
    /** Its place among its kind in the unsearched list; equal places go by title. */
    val order: Int = 0,
) {
    val key get() = EntryKey(kind, id)
}
