package orrery.catalog

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * An optional setup modifier. [effect] is set exactly when [changesLimits] or [changesGameEnd] is true;
 * [firstPrinted] only when the event is older than its [box].
 */
@Serializable
data class GalacticEvent(
    val id: GalacticEventId,
    val name: String,
    @SerialName("expansion") val box: Box,
    val complexity: Int,
    val changesLimits: Boolean,
    val changesGameEnd: Boolean,
    val affects: List<Area>,
    val effect: Effect?,
    val withoutPok: WithoutPok,
    val confidence: Confidence,
    val summary: String,
    val firstPrinted: Box? = null,
    val vpSourceId: VpSourceId? = null,
    val note: String? = null,
) {
    /** An area of play the event touches. */
    @Serializable
    enum class Area {
        @SerialName("agenda")
        Agenda,

        /** Action cards, relics or alliance cards. */
        @SerialName("cards")
        Cards,

        @SerialName("combat")
        Combat,

        @SerialName("economy")
        Economy,

        @SerialName("elimination")
        Elimination,

        @SerialName("game_end")
        GameEnd,

        @SerialName("leaders")
        Leaders,

        @SerialName("limits")
        Limits,

        @SerialName("map")
        Map,

        @SerialName("movement")
        Movement,

        @SerialName("scoring")
        Scoring,

        @SerialName("setup")
        Setup,

        @SerialName("technology")
        Technology,

        @SerialName("units")
        Units,
    }

    /** What the event changes about player limits and the end of the game; null means unchanged. */
    @Serializable
    data class Effect(
        val publicsPerStatusPhase: PublicsPerStatusPhase? = null,
        val publicsRevealed: PublicsRevealed? = null,
        val gameEnds: GameEnds? = null,
        val winner: Winner? = null,
        val tieBreak: TieBreak? = null,
        val commodityLimit: CommodityLimit? = null,
        val replenishGains: ReplenishGains? = null,
    )

    @Serializable
    enum class PublicsPerStatusPhase {
        @SerialName("unlimited")
        Unlimited,
    }

    @Serializable
    enum class PublicsRevealed {
        @SerialName("all_at_setup")
        AllAtSetup,
    }

    @Serializable
    enum class GameEnds {
        @SerialName("end_of_status_phase_with_target_reached")
        EndOfStatusPhaseWithTargetReached,
    }

    @Serializable
    enum class Winner {
        @SerialName("most_vp")
        MostVp,
    }

    @Serializable
    enum class TieBreak {
        @SerialName("planet_influence_plus_unspent_trade_goods")
        PlanetInfluencePlusUnspentTradeGoods,
    }

    @Serializable
    enum class CommodityLimit {
        @SerialName("none")
        Unlimited,
    }

    @Serializable
    enum class ReplenishGains {
        /** Replenishing adds the faction's commodity value on top of what is held. */
        @SerialName("commodity_value")
        CommodityValue,
    }

    @Serializable
    enum class WithoutPok {
        @SerialName("playable")
        Playable,

        /** Playable, leaving out the Prophecy of Kings parts. */
        @SerialName("partial")
        Partial,

        @SerialName("removed")
        Removed,

        @SerialName("unclear")
        Unclear,
    }

    @Serializable
    enum class Confidence {
        @SerialName("high")
        High,

        @SerialName("medium")
        Medium,
    }
}
