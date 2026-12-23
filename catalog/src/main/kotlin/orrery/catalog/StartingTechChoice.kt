package orrery.catalog

import kotlinx.serialization.Serializable

/**
 * Technologies a faction picks at setup. [options] is null when the pool depends on the game, and
 * [rule] then says what it is.
 */
@Serializable
data class StartingTechChoice(val count: Int, val rule: String, val options: List<TechId>? = null)
