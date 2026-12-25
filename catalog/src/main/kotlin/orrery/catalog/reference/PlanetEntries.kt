package orrery.catalog.reference

import orrery.catalog.Catalog
import orrery.catalog.Planet
import orrery.catalog.PlanetKind
import orrery.catalog.PlanetReprint
import orrery.catalog.PlanetTrait
import orrery.catalog.Ruleset
import orrery.catalog.TechSpecialty

internal fun Catalog.planetEntries(ruleset: Ruleset? = null): List<Entry> {
    val factionNames = factions.associate { it.id to it.name }
    return planets.map { planet ->
        // A planet of the same name from a later box replaces this one.
        val replaced = planets.any { it.name == planet.name && it.box > planet.box }
        val shown = ruleset?.planet(planet.id) ?: planet
        // Outside a game nobody has said which printing is meant, so both are there.
        val other = planet.reprint.takeIf { ruleset == null }
        shown.entry(replaced, planet.factionHome?.let(factionNames::getValue), other)
    }
}

private fun Planet.entry(replaced: Boolean, home: String?, reprint: PlanetReprint?): Entry {
    val values = "$resources resources, $influence influence"
    val place =
        tileId?.value?.let {
            if (it.startsWith("fracture")) "In the Fracture" else "Tile ${it.uppercase()}"
        }
    val subtitle = listOfNotNull(kind.label, values, place, "earlier printing".takeIf { replaced })
    return Entry(
        kind = EntryKind.Planet,
        id = id.value,
        title = name,
        subtitle = subtitle.joinToString(" · "),
        box = box,
        details =
            listOfNotNull(
                Section("Values", listOfNotNull("Resources: $resources", "Influence: $influence", reprint?.text())),
                traits.takeIf { it.isNotEmpty() }?.let { all -> Section("Trait", all.map { it.label }) },
                techSpecialty.takeIf { it.isNotEmpty() }?.let { all ->
                    Section("Technology specialty", all.map { it.label })
                },
                legendaryAbility?.let { Section("Legendary ability: ${it.name}", listOf(it.summary)) },
                home?.let { Section("Home planet of", listOf(it)) },
                Section("Where", listOf(place?.let { "$it." } ?: "Not printed on any system tile.")),
                Section("Kind", listOfNotNull(kind.label, kind.explanation, extra())),
            ),
        older = replaced,
    )
}

private fun PlanetReprint.text() = "In ${box.label}: $resources resources, $influence influence"

private fun Planet.extra(): String? = when {
    id.value == "triad" -> "Both values rise by 1 for each different type of relic fragment you own."
    relicOnFirstControl -> "The first player to take control of it gains a relic."
    else -> null
}

private val PlanetKind.label
    get() =
        when (this) {
            PlanetKind.Planet -> "Planet"
            PlanetKind.SpaceStation -> "Space station"
            PlanetKind.PlanetCard -> "Planet card"
        }

private val PlanetKind.explanation
    get() =
        when (this) {
            PlanetKind.Planet -> null
            PlanetKind.SpaceStation -> "Not a planet for objectives, voting or home control, and holds no units."
            PlanetKind.PlanetCard -> "Spent like a planet, but not on the board."
        }

private val PlanetTrait.label
    get() =
        when (this) {
            PlanetTrait.Cultural -> "Cultural"
            PlanetTrait.Hazardous -> "Hazardous"
            PlanetTrait.Industrial -> "Industrial"
        }

private val TechSpecialty.label
    get() =
        when (this) {
            TechSpecialty.Blue -> "Blue (propulsion)"
            TechSpecialty.Green -> "Green (biotic)"
            TechSpecialty.Yellow -> "Yellow (cybernetic)"
            TechSpecialty.Red -> "Red (warfare)"
        }
