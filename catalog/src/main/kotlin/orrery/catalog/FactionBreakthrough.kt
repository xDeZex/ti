package orrery.catalog

import kotlinx.serialization.Serializable

/** A faction's breakthrough as its sheet lists it; [synergy] is empty when it has none. */
@Serializable
data class FactionBreakthrough(
    val id: BreakthroughId,
    val name: String,
    val summary: String,
    val synergy: List<TechSpecialty>,
)
