package orrery.catalog

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** The four research colours, plus the two kinds of card that have none. */
@Serializable
enum class TechColor {
    @SerialName("blue")
    Blue,

    @SerialName("green")
    Green,

    @SerialName("red")
    Red,

    @SerialName("yellow")
    Yellow,

    /** A unit upgrade: it satisfies no prerequisite. */
    @SerialName("unit")
    UnitUpgrade,

    @SerialName("none")
    Colorless,
}

/** How many owned technologies of each colour research needs. */
@Serializable
data class Prerequisites(val blue: Int, val green: Int, val red: Int, val yellow: Int)

/** Tells apart printings that share a name. */
@Serializable
enum class TechVersion {
    @SerialName("base")
    Base,

    @SerialName("\u03a9")
    Omega,

    @SerialName("\u03a9\u03a9")
    DoubleOmega,

    @SerialName("codex3")
    Codex3,
}

/** Where an id comes from when it is not the community data's. */
@Serializable
enum class TechIdSource {
    /** An old printing whose id was invented for this catalog. */
    @SerialName("local")
    Local,
}

/**
 * [factionId] is null for technologies everyone can research; the three Keleres variants share `keleres`.
 * [current] is false for a printing that a later box replaced.
 */
@Serializable
data class Technology(
    val id: TechId,
    val name: String,
    val color: TechColor,
    val prerequisites: Prerequisites,
    val factionId: FactionId? = null,
    @SerialName("expansion") val box: Box,
    val summary: String,
    val current: Boolean,
    val version: TechVersion? = null,
    val supersededBy: TechId? = null,
    /** The unit profile a unit upgrade gives. */
    val unitId: UnitId? = null,
    /** The generic upgrade that a faction's upgrade replaces. */
    val unitUpgradeOf: TechId? = null,
    /** The other face of a double-sided card. */
    val flipSideId: TechId? = null,
    val idSource: TechIdSource? = null,
    val movedToBreakthroughId: BreakthroughId? = null,
    /** False for a face that is only reached by flipping the card. */
    val researchable: Boolean = true,
)
