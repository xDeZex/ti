package orrery.catalog

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class PlanetKind {
    @SerialName("planet")
    Planet,

    /** Not a planet for objectives, voting or home control, and holds no units. */
    @SerialName("spaceStation")
    SpaceStation,

    /** Spent like a planet, but not on the board. */
    @SerialName("planetCard")
    PlanetCard,
}

@Serializable
enum class PlanetTrait {
    @SerialName("cultural")
    Cultural,

    @SerialName("hazardous")
    Hazardous,

    @SerialName("industrial")
    Industrial,
}

@Serializable
enum class TechSpecialty {
    /** Propulsion. */
    @SerialName("blue")
    Blue,

    /** Biotic. */
    @SerialName("green")
    Green,

    /** Cybernetic. */
    @SerialName("yellow")
    Yellow,

    /** Warfare. */
    @SerialName("red")
    Red,
}

@Serializable
data class LegendaryAbility(val name: String, val summary: String)

/**
 * A planet, space station or planet card.
 *
 * [tileId] is null for what no tile prints. [factionHome] is the faction the home system belongs to;
 * factions that borrow another's home system are not listed here.
 * A repeated entry in [techSpecialty] is a double specialty. [vpSourceId] is set for a planet worth a point while held.
 * [faceOf] is set for the other side of a planet card and names that card. A [scenarioOnly] planet is in no ordinary
 * game. Neither is a planet to take or to elect. [reprint] has the values of a later printing of the same card.
 */
@Serializable
data class Planet(
    val id: PlanetId,
    val name: String,
    val kind: PlanetKind,
    val resources: Int,
    val influence: Int,
    val traits: List<PlanetTrait>,
    val techSpecialty: List<TechSpecialty>,
    val legendary: Boolean,
    val tileId: TileId?,
    val factionHome: FactionId?,
    @SerialName("expansion") val box: Box,
    val legendaryAbility: LegendaryAbility? = null,
    val relicOnFirstControl: Boolean = false,
    val note: String? = null,
    val vpSourceId: VpSourceId? = null,
    val faceOf: PlanetId? = null,
    val scenarioOnly: Boolean = false,
    val reprint: PlanetReprint? = null,
)

/** What a planet gives as [box] prints it again. */
@Serializable
data class PlanetReprint(@SerialName("expansion") val box: Box, val resources: Int, val influence: Int)

private const val MECATOL_REX = "Mecatol Rex"

/** Whether this is Mecatol Rex, in whichever printing. */
val Planet.isMecatolRex: Boolean get() = name == MECATOL_REX
