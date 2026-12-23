package orrery.galaxy

import orrery.catalog.Box
import orrery.catalog.Catalog
import orrery.catalog.FactionId
import orrery.catalog.MapLayout
import orrery.catalog.Planet
import orrery.catalog.PlanetKind
import orrery.catalog.SystemTile
import orrery.catalog.SystemType

/** A system tile with its planets looked up. [homeFaction] is the name of the faction whose home system it is. */
data class Tile(
    val system: SystemTile,
    val planets: List<Planet>,
    val spaceStations: List<Planet>,
    val homeFaction: String?,
) {
    val id: String get() = system.tileId.value
    val type: SystemType get() = system.type
    val box: Box get() = system.box
}

/** The catalog as the galaxy reads it: tiles by number, the factions of a draft and the 6-player board. */
class Atlas(internal val catalog: Catalog) {
    private val byId: Map<String, Tile> = run {
        val planets = catalog.planets.associateBy { it.id }
        val factions: Map<FactionId, String> = catalog.factions.associate { it.id to it.name }
        catalog.systems.associate { system ->
            val (stations, worlds) = system.planets.map { planets.getValue(it) }
                .partition { it.kind == PlanetKind.SpaceStation }
            system.tileId.value to Tile(system, worlds, stations, system.factionHome?.let { factions.getValue(it) })
        }
    }

    val all: Collection<Tile> get() = byId.values

    val layout: MapLayout = catalog.mapLayouts.single { it.playerCount == PLAYERS }

    val factions: List<Faction> = draftFactions(catalog.factions)

    /**
     * The tile a map token names, or null if there is none. Accepts "1" for "01", either case of a face
     * letter, and a rotation after the letter ("83A60").
     */
    operator fun get(id: String): Tile? {
        val token = id.lowercase()
        byId[token]?.let { return it }
        val (number, face) = numberedToken.matchEntire(token)?.destructured ?: return null
        return byId[number.trimStart('0').padStart(2, '0') + face]
    }

    /** The Mecatol Rex tiles, one for each box that prints one. */
    internal val centres: List<Tile> = all.filter { it.type == SystemType.Mecatol }

    internal fun centre(box: Box): String = centres.single { it.box == box }.id

    /** The face of the Wormhole Nexus that starts up. */
    internal val nexus: String = all.single { it.type == SystemType.Nexus && it.id.endsWith("a") }.id
}

/** A tile number, then optionally a face letter and, only after a letter, a rotation. */
private val numberedToken = Regex("""(\d+)(?:([ab])\d*)?""")
