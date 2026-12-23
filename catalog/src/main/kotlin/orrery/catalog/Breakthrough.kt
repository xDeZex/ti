package orrery.catalog

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * One face of a faction's breakthrough card. [synergy] is the two colours it links, empty when it links none.
 *
 * The Keleres card is one item for all three setup variants: its [factionId] is their [Faction.ruleFactionId] and
 * [factionIds] names the variants.
 */
@Serializable
data class Breakthrough(
    val id: BreakthroughId,
    val name: String,
    val factionId: FactionId,
    val synergy: List<TechSpecialty>,
    @SerialName("expansion") val box: Box,
    val summary: String,
    val factionIds: List<FactionId> = emptyList(),
    val flipsTo: BreakthroughId? = null,
    val flipsFrom: BreakthroughId? = null,
    val startsUnlocked: Boolean = false,
)
