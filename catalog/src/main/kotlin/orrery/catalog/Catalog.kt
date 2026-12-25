package orrery.catalog

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * All game facts, as they stand in the data files: every box and every printing. [Ruleset] says which of them
 * one game uses. Loading parses every file, so do it once and off the main thread.
 */
class Catalog(
    val strategyCards: List<StrategyCard> = emptyList(),
    val factions: List<Faction> = emptyList(),
    val technologies: List<Technology> = emptyList(),
    val units: List<UnitProfile> = emptyList(),
    val objectives: List<Objective> = emptyList(),
    val planets: List<Planet> = emptyList(),
    val systems: List<SystemTile> = emptyList(),
    val vpSources: List<VpSourceEntry> = emptyList(),
    val combatModifiers: List<CombatModifier> = emptyList(),
    val agendas: List<Agenda> = emptyList(),
    val relics: List<Relic> = emptyList(),
    val breakthroughs: List<Breakthrough> = emptyList(),
    val galacticEvents: List<GalacticEvent> = emptyList(),
    val mapLayouts: List<MapLayout> = emptyList(),
    val expeditionSlices: List<ExpeditionSlice> = emptyList(),
    /** The combat modifiers that work for every side without being switched on, at the table this catalog is for. */
    val tableWide: Set<CombatModifierId> = emptySet(),
) {
    companion object {
        fun load(): Catalog = Catalog(
            strategyCards = items("strategy-cards"),
            factions = items("factions"),
            technologies = items("technologies"),
            units = items("units"),
            objectives = items("objectives"),
            planets = items("planets"),
            systems = items("systems"),
            vpSources = items("vp-sources"),
            combatModifiers = items("combat-modifiers"),
            agendas = items("agendas"),
            relics = items("relics"),
            breakthroughs = items("breakthroughs"),
            galacticEvents = items("galactic-events"),
            mapLayouts = items("map-layouts"),
            expeditionSlices = items("expedition"),
        )
    }
}

/** The shape every data file shares; its `_meta` is for people. */
@Serializable
private class DataFile<T>(val items: List<T>)

private val json = Json { ignoreUnknownKeys = true }

private inline fun <reified T> items(file: String): List<T> {
    val path = "/catalog/$file.json"
    val stream = checkNotNull(Catalog::class.java.getResourceAsStream(path)) { "missing resource $path" }
    return json.decodeFromString<DataFile<T>>(stream.use { it.readBytes().decodeToString() }).items
}
