package orrery.game.score

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import orrery.catalog.ObjectiveId
import orrery.catalog.VpSourceId

/** Where a victory point came from. */
@Serializable
sealed interface VpSource {
    @Serializable
    @SerialName("objective")
    data class Objective(val id: ObjectiveId) : VpSource

    @Serializable
    @SerialName("custodians")
    data object Custodians : VpSource

    /** The point for holding Mecatol Rex when the Imperial strategy card is played. */
    @Serializable
    @SerialName("imperial")
    data object Imperial : VpSource

    /** An entry of the catalog's list of other sources. */
    @Serializable
    @SerialName("named")
    data class Named(val id: VpSourceId) : VpSource

    /** Given or taken by hand. */
    @Serializable
    @SerialName("manual")
    data class Manual(val note: String = "") : VpSource
}
