package orrery.catalog

import kotlinx.serialization.Serializable

@Serializable
data class Leaders(
    val agent: Leader,
    val commander: Leader,
    val hero: Leader,
    val additionalAgents: List<Leader> = emptyList(),
)
