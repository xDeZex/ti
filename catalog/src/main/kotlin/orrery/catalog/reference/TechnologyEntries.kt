package orrery.catalog.reference

import orrery.catalog.Catalog
import orrery.catalog.FactionId
import orrery.catalog.Prerequisites
import orrery.catalog.TechColor
import orrery.catalog.Technology

internal fun Catalog.technologyEntries(): List<Entry> = technologies.map(::technologyEntry)

private fun Catalog.technologyEntry(tech: Technology) = Entry(
    kind = EntryKind.Technology,
    id = tech.id.value,
    title = tech.name,
    subtitle =
        listOfNotNull(
            kindLabel(tech.color),
            tech.factionId?.let(::techOwner),
            if (tech.current) null else "earlier printing (${tech.box.label})",
        ).joinToString(", "),
    box = tech.box,
    details =
        listOf(
            Section(null, listOf(tech.summary)),
            Section("Colour", listOf(colourLine(tech.color))),
            Section("Prerequisites", listOf(prerequisiteLine(tech.prerequisites))),
            Section("Faction", listOf(tech.factionId?.let(::techOwner) ?: "Any faction can research it")),
            Section("Related", relatedLines(tech)),
        ).filter { it.lines.isNotEmpty() },
    older = !tech.current,
)

private fun Catalog.techOwner(id: FactionId): String =
    if (id.value == "keleres") "The Council Keleres" else factions.first { it.id == id }.name

private fun kindLabel(color: TechColor) = when (color) {
    TechColor.Blue -> "Blue technology"
    TechColor.Green -> "Green technology"
    TechColor.Red -> "Red technology"
    TechColor.Yellow -> "Yellow technology"
    TechColor.UnitUpgrade -> "Unit upgrade"
    TechColor.Colorless -> "Colourless technology"
}

private fun colourLine(color: TechColor) = when (color) {
    TechColor.Blue -> "Blue"
    TechColor.Green -> "Green"
    TechColor.Red -> "Red"
    TechColor.Yellow -> "Yellow"
    TechColor.UnitUpgrade -> "Unit upgrade: counts toward no prerequisite"
    TechColor.Colorless -> "No colour"
}

private fun prerequisiteLine(need: Prerequisites) = listOf(
    need.blue to "blue",
    need.green to "green",
    need.red to "red",
    need.yellow to "yellow",
).filter { it.first > 0 }
    .joinToString(", ") { (count, colour) -> "$count $colour" }
    .ifEmpty { "None" }

private fun Catalog.relatedLines(tech: Technology): List<String> {
    val byId = technologies.associateBy { it.id }
    return buildList {
        tech.unitId?.let { id -> add("Unit: ${units.first { it.id == id }.name}") }
        tech.unitUpgradeOf?.let { add("Takes the place of ${byId.getValue(it).name}") }
        tech.supersededBy?.let {
            val next = byId.getValue(it)
            val name = if (next.name == tech.name) "a later printing" else next.name
            add("Replaced by $name (${next.box.label})")
        }
        tech.movedToBreakthroughId?.let { id ->
            add("Now a breakthrough: ${breakthroughs.first { it.id == id }.name}")
        }
        tech.flipSideId?.let {
            val other = byId.getValue(it)
            val owner = other.factionId?.let { faction -> " (${techOwner(faction)})" }.orEmpty()
            add("Other side of the card: ${other.name}$owner")
        }
        if (!tech.researchable) add("Cannot be researched: reached only by flipping the card")
    }
}
