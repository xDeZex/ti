package orrery.catalog

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class StartingUnits(val counts: UnitCounts, val placement: String)

/** How many of each unit a faction sets up with. */
@Serializable
data class UnitCounts(
    val infantry: Int = 0,
    val mech: Int = 0,
    val fighter: Int = 0,
    val destroyer: Int = 0,
    val cruiser: Int = 0,
    val carrier: Int = 0,
    val dreadnought: Int = 0,
    val flagship: Int = 0,
    @SerialName("warsun") val warSun: Int = 0,
    val pds: Int = 0,
    @SerialName("spacedock") val spaceDock: Int = 0,
)
