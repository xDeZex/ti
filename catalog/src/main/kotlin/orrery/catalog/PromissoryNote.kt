package orrery.catalog

import kotlinx.serialization.Serializable

@Serializable
data class PromissoryNote(val id: String, val name: String, val summary: String)
