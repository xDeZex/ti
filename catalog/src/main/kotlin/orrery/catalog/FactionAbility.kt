package orrery.catalog

import kotlinx.serialization.Serializable

@Serializable
data class FactionAbility(val id: String, val name: String, val summary: String)
