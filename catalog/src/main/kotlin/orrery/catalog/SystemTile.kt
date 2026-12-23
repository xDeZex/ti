package orrery.catalog

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** The kind of tile; [Blue], [Red] and [Green] are the colour of the tile back. */
@Serializable
enum class SystemType {
    @SerialName("blue")
    Blue,

    @SerialName("red")
    Red,

    @SerialName("green")
    Green,

    @SerialName("mecatol")
    Mecatol,

    @SerialName("nexus")
    Nexus,

    @SerialName("hyperlane")
    Hyperlane,

    @SerialName("fracture")
    Fracture,

    @SerialName("special")
    Special,

    @SerialName("scenario")
    Scenario,
}

@Serializable
enum class Anomaly {
    @SerialName("asteroidField")
    AsteroidField,

    @SerialName("entropicScar")
    EntropicScar,

    @SerialName("gravityRift")
    GravityRift,

    @SerialName("nebula")
    Nebula,

    @SerialName("supernova")
    Supernova,
}

@Serializable
enum class Wormhole {
    @SerialName("alpha")
    Alpha,

    @SerialName("beta")
    Beta,

    @SerialName("gamma")
    Gamma,

    @SerialName("delta")
    Delta,

    @SerialName("epsilon")
    Epsilon,
}

/**
 * What a system tile shows. Tokens added during play are game state, not listed here.
 *
 * [physicalTile] is set where one piece of cardboard is split into several entries.
 */
@Serializable
data class SystemTile(
    val tileId: TileId,
    val type: SystemType,
    val planets: List<PlanetId>,
    val anomalies: List<Anomaly>,
    val wormholes: List<Wormhole>,
    @SerialName("expansion") val box: Box,
    val factionHome: FactionId? = null,
    val physicalTile: TileId? = null,
    val egress: Boolean = false,
    val note: String? = null,
)
