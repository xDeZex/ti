package orrery.catalog.reference

import orrery.catalog.Breakthrough
import orrery.catalog.Catalog
import orrery.catalog.TechSpecialty

internal fun Catalog.breakthroughEntries(): List<Entry> = breakthroughs.map { card ->
    val faction = ownerName(card.factionId)
    Entry(
        kind = EntryKind.Breakthrough,
        id = card.id.value,
        title = card.name,
        subtitle = "Breakthrough, $faction",
        box = card.box,
        details =
            listOfNotNull(
                Section(null, listOf(card.summary)),
                Section("Faction", listOf(faction) + variantNames(card)),
                Section("Synergy", listOf(synergyLine(card.synergy))),
                otherFace(card)?.let { Section("Other side", listOf(it)) },
                Section("Setup", listOf("Starts the game unlocked")).takeIf { card.startsUnlocked },
            ),
    )
}

private fun Catalog.variantNames(card: Breakthrough): List<String> = card.factionIds.map(::ownerName)

private fun Catalog.otherFace(card: Breakthrough): String? {
    val id = card.flipsTo ?: card.flipsFrom ?: return null
    val other = breakthroughs.first { it.id == id }.name
    return if (card.flipsTo != null) "Flips to $other" else "Flipped from $other"
}

private fun synergyLine(colours: List<TechSpecialty>): String {
    if (colours.isEmpty()) return "No technology synergy"
    val names =
        colours.joinToString(" and ") {
            when (it) {
                TechSpecialty.Blue -> "blue (propulsion)"
                TechSpecialty.Green -> "green (biotic)"
                TechSpecialty.Yellow -> "yellow (cybernetic)"
                TechSpecialty.Red -> "red (warfare)"
            }
        }
    return "Links $names technology"
}
