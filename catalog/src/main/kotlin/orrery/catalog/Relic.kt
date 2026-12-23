package orrery.catalog

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class RelicUse {
    /** Usable again after it readies. */
    @SerialName("exhaust")
    Exhaust,

    /** Spends a relic. */
    @SerialName("purge")
    Purge,

    @SerialName("passive")
    Passive,

    @SerialName("on_gain")
    OnGain,

    /** Moves permanently onto a planet. */
    @SerialName("attach")
    Attach,
}

/**
 * [vpMovable] means the point follows the card and can be lost. [requiresPok] is false for the relics that are also in
 * the deck of a base game with Thunder's Edge. [tradable] is true only when the card's own text allows it.
 */
@Serializable
data class Relic(
    val id: RelicId,
    val name: String,
    @SerialName("expansion") val box: Box,
    val current: Boolean,
    val supersededBy: RelicId? = null,
    val use: List<RelicUse>,
    val grantsVp: Boolean,
    val vpMovable: Boolean,
    val vpSourceId: VpSourceId? = null,
    val affectsCombat: Boolean,
    val combatModifierId: CombatModifierId? = null,
    val requiresPok: Boolean,
    val tradable: Boolean,
    val summary: String,
)
