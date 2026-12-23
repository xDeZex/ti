package orrery.catalog

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** One of the parts of the Thunder's Edge expedition. A player claims it at the end of their turn for its [cost]. */
@Serializable
data class ExpeditionSlice(
    val id: ExpeditionSliceId,
    val name: String,
    @SerialName("expansion") val box: Box,
    val cost: String,
)
