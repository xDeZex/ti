package orrery.catalog

import kotlinx.serialization.Serializable

@Serializable
@JvmInline
value class StrategyCardId(val value: String)

/** What playing the secondary costs; [other] words anything that is not a strategy token. */
@Serializable
data class SecondaryCost(val strategyTokens: Int = 0, val other: String? = null)

/** [current] is false for a printing that a later box replaced. */
@Serializable
data class StrategyCard(
    val id: StrategyCardId,
    val name: String,
    val initiative: Int,
    val set: String,
    val current: Boolean,
    val primary: List<String> = emptyList(),
    val secondary: List<String> = emptyList(),
    val secondaryCost: SecondaryCost = SecondaryCost(),
    val confidence: String = "",
    val replaces: StrategyCardId? = null,
    val supersededBy: StrategyCardId? = null,
    val alsoUsedBy: String? = null,
) {
    /** Whoever plays it hands on the speaker token. */
    val movesSpeaker: Boolean get() = id == POLITICS

    /** Whoever plays it scores there and then, not in the status phase. */
    val scoresPoints: Boolean get() = id == IMPERIAL

    val box: Box
        get() = when (set) {
            "base" -> Box.Base
            "codex1" -> Box.Codex1
            "thunders-edge" -> Box.ThundersEdge
            else -> error("strategy card ${id.value}: unknown set $set")
        }
}

private val POLITICS = StrategyCardId("politics")
private val IMPERIAL = StrategyCardId("imperial")
