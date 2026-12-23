package orrery.catalog

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class Complexity {
    Low,
    Moderate,
    High,
}

/**
 * One faction sheet. The Keleres are one item per setup variant, and a faction that only appears by
 * flipping another during the game is not [selectable].
 */
@Serializable
data class Faction(
    val id: FactionId,
    val name: String,
    val shortName: String,
    @SerialName("expansion") val box: Box,
    val selectable: Boolean,
    val complexity: Complexity,
    val commodities: Int,
    /** The home system off the map for factions with a [mapTileId]. */
    val homeSystemTileId: TileId,
    val homePlanets: List<PlanetId>,
    val startingTech: List<TechId>,
    val startingUnits: StartingUnits,
    val factionTechs: List<TechId>,
    val factionUnits: List<UnitId>,
    val abilities: List<FactionAbility>,
    val leaders: Leaders,
    val promissoryNote: PromissoryNote,
    val breakthrough: FactionBreakthrough,
    val notes: List<FactionNote>,
    val startingTechChoice: StartingTechChoice? = null,
    val additionalPromissoryNotes: List<PromissoryNote> = emptyList(),
    /** The tile that takes the home position on the map instead of the home system. */
    val mapTileId: TileId? = null,
    /** The faction this is a setup variant of; it has no item of its own. */
    val variantOf: FactionId? = null,
    /** The faction that cannot be in the same game as this variant. */
    val excludesFaction: FactionId? = null,
    /** The id other data files use for this faction's components, when it is not [id]. */
    val ruleFactionId: FactionId? = null,
    val flipsTo: FactionId? = null,
    val flipsFrom: FactionId? = null,
    val startsWithBreakthrough: Boolean = false,
) {
    /** The id its technologies, units and breakthrough name as their owner: the three Keleres variants share one. */
    val componentOwner: FactionId get() = ruleFactionId ?: id
}
