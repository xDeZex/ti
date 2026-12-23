package orrery.catalog

import kotlinx.serialization.Serializable

@Serializable
data class Leader(val id: String, val name: String, val summary: String, val unlock: String)
