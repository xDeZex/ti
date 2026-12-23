package orrery.catalog

import kotlinx.serialization.Serializable

@Serializable
@JvmInline
value class StrategyCardId(val value: String)

/** [current] is false for a printing that a later box replaced. */
@Serializable
data class StrategyCard(
    val id: StrategyCardId,
    val name: String,
    val initiative: Int,
    val set: String,
    val current: Boolean,
)
