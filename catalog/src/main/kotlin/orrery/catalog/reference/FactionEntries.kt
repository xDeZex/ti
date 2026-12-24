package orrery.catalog.reference

import orrery.catalog.Box
import orrery.catalog.Catalog
import orrery.catalog.Faction
import orrery.catalog.FactionId
import orrery.catalog.Leader
import orrery.catalog.NoteTopic
import orrery.catalog.Planet
import orrery.catalog.PromissoryNote
import orrery.catalog.TechId
import orrery.catalog.UnitCounts
import orrery.catalog.UnitId

internal fun Catalog.factionEntries(): List<Entry> {
    val names = FactionNames(this)
    return factions.map(names::entry)
}

/** Turns the ids on a faction sheet into what a player reads. */
private class FactionNames(catalog: Catalog) {
    private val factions = catalog.factions.associateBy { it.id }
    private val planets = catalog.planets.associateBy { it.id }
    private val technologies = catalog.technologies.associateBy { it.id }
    private val units = catalog.units.associateBy { it.id }

    fun entry(faction: Faction): Entry {
        val home = faction.homePlanets.map(planets::getValue)
        return Entry(
            kind = EntryKind.Faction,
            id = faction.id.value,
            title = faction.name,
            subtitle = subtitle(faction, home),
            box = faction.box,
            details =
                listOf(
                    Section(null, overview(faction)),
                    Section("Home system", homeSystem(faction, home)),
                    Section("Starting units", startingUnits(faction)),
                    Section("Starting technology", startingTechnology(faction)),
                    Section("Abilities", faction.abilities.map { "${it.name}: ${it.summary}" }),
                    Section("Faction technologies", faction.factionTechs.flatMap(::technologyPrintings)),
                    Section("Faction units", faction.factionUnits.flatMap(::unitPrintings)),
                    Section(
                        "Agent",
                        (listOf(faction.leaders.agent) + faction.leaders.additionalAgents).flatMap(::leader),
                    ),
                    Section("Commander", leader(faction.leaders.commander)),
                    Section("Hero", leader(faction.leaders.hero)),
                    Section("Promissory note", promissoryNotes(faction)),
                    Section("Breakthrough", breakthrough(faction)),
                    Section("Remember", reminders(faction)),
                ).filter { it.lines.isNotEmpty() },
        )
    }

    private fun name(faction: Faction, other: (Faction) -> FactionId?): String? =
        other(faction)?.let { factions.getValue(it).name }

    private fun subtitle(faction: Faction, home: List<Planet>): String {
        val excluded = name(faction) { it.excludesFaction }
        val flippedFrom = name(faction) { it.flipsFrom }
        return when {
            excluded != null -> "Keleres setup on the home system of $excluded"
            flippedFrom != null -> "Flipped side of $flippedFrom"
            else -> "Home: " + home.joinToString { it.name }
        }
    }

    private fun overview(faction: Faction) = listOfNotNull(
        "Commodities: ${faction.commodities}",
        name(faction) { it.excludesFaction }?.let { "Cannot be in the same game as $it." },
        name(faction) { it.flipsTo }?.let { "Can flip into $it during the game." },
        name(faction) { it.flipsFrom }?.let { "Not chosen at setup: $it flips into it during the game." },
    )

    private fun homeSystem(faction: Faction, home: List<Planet>): List<String> {
        val tile = "System tile ${faction.homeSystemTileId.value}"
        val gate = faction.mapTileId?.let { "Kept off the map; tile ${it.value} takes the home position." }
        return listOfNotNull(tile, gate) + home.map(::planet)
    }

    private fun planet(planet: Planet): String {
        val specialties = planet.techSpecialty.joinToString("") { ", ${it.name.lowercase()} specialty" }
        return "${planet.name}: resources ${planet.resources}, influence ${planet.influence}$specialties"
    }

    private fun startingUnits(faction: Faction): List<String> {
        val counts = faction.startingUnits.counts
        return listOfNotNull(listed(counts).ifEmpty { null }, faction.startingUnits.placement)
    }

    private fun listed(counts: UnitCounts) = listOf(
        Triple(counts.flagship, "flagship", "flagships"),
        Triple(counts.warSun, "war sun", "war suns"),
        Triple(counts.dreadnought, "dreadnought", "dreadnoughts"),
        Triple(counts.carrier, "carrier", "carriers"),
        Triple(counts.cruiser, "cruiser", "cruisers"),
        Triple(counts.destroyer, "destroyer", "destroyers"),
        Triple(counts.fighter, "fighter", "fighters"),
        Triple(counts.infantry, "infantry", "infantry"),
        Triple(counts.mech, "mech", "mechs"),
        Triple(counts.spaceDock, "space dock", "space docks"),
        Triple(counts.pds, "PDS", "PDS"),
    ).filter { it.first > 0 }.joinToString { (count, one, many) -> "$count ${if (count == 1) one else many}" }

    private fun technology(id: TechId) = technologies.getValue(id)

    /** The card, and the printing a game without Thunder's Edge has in its place. */
    private fun technologyPrintings(id: TechId): List<String> {
        val older = technologies.values.filter { it.supersededBy == id && technology(id).box == Box.ThundersEdge }
        return listOf(technology(id).name) + older.map { earlier(it.name, it.box) }
    }

    private fun unitPrintings(id: UnitId): List<String> {
        val card = units.getValue(id)
        val older = units.values.filter { it.supersededBy == id && card.box == Box.ThundersEdge }
        return listOf(card.name) + older.map { earlier(it.name, it.box) }
    }

    private fun earlier(name: String, box: Box) = "$name (earlier printing, ${box.label})"

    private fun startingTechnology(faction: Faction): List<String> {
        val given = faction.startingTech.map { technology(it).name }
        val choice = faction.startingTechChoice ?: return given
        val options = choice.options?.let { ids -> "Choose from: " + ids.joinToString { technology(it).name } }
        return given + listOfNotNull(choice.rule, options)
    }

    private fun leader(leader: Leader) = listOf("${leader.name}: ${leader.summary}", "Unlock: ${leader.unlock}")

    private fun promissoryNotes(faction: Faction) =
        (listOf(faction.promissoryNote) + faction.additionalPromissoryNotes).map { note: PromissoryNote ->
            "${note.name}: ${note.summary}"
        }

    private fun breakthrough(faction: Faction): List<String> {
        val card = faction.breakthrough
        return listOfNotNull(
            "${card.name}: ${card.summary}",
            card.synergy.takeIf { it.isNotEmpty() }?.joinToString(" and ", "Synergy: ") { it.name.lowercase() },
            "Starts the game with it.".takeIf { faction.startsWithBreakthrough },
        )
    }

    /** Flip notes are left out: the overview already says which faction turns into which. */
    private fun reminders(faction: Faction) = faction.notes
        .filterNot { NoteTopic.FactionFlip in it.affects }
        .map { note -> note.text.removePrefix("Remind: ").replaceFirstChar { it.uppercase() } }
}
