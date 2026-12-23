package orrery.catalog

import kotlinx.serialization.Serializable

/** What the players agreed on before the game. It is part of the log. */
@Serializable
data class RulesetConfig(
    val pok: Boolean,
    val thundersEdge: Boolean,
    val vpTarget: Int,
    val galacticEvents: Set<GalacticEventId>,
)

/** The one place that knows what the boxes change. Two rulesets with the same [config] are equal. */
class Ruleset(val config: RulesetConfig, private val catalog: Catalog) {
    fun with(config: RulesetConfig): Ruleset = Ruleset(config, catalog)

    override fun equals(other: Any?): Boolean = other is Ruleset && other.config == config

    override fun hashCode(): Int = config.hashCode()

    override fun toString(): String = "Ruleset($config)"
}
