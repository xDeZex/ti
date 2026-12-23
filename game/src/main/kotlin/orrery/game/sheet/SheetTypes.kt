package orrery.game.sheet

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** What a seat counts. [label] is how one says more than one of them. */
@Serializable
enum class Counter(val label: String) {
    @SerialName("tradeGoods")
    TradeGoods("trade goods"),

    @SerialName("commodities")
    Commodities("commodities"),

    @SerialName("tactic")
    Tactic("tactic tokens"),

    @SerialName("fleet")
    Fleet("fleet tokens"),

    @SerialName("strategy")
    Strategy("strategy tokens"),
}

/** A leader starts [Locked], or [Ready] if it needs no unlocking. */
@Serializable
enum class LeaderStatus {
    @SerialName("locked")
    Locked,

    @SerialName("ready")
    Ready,

    @SerialName("exhausted")
    Exhausted,

    @SerialName("purged")
    Purged,
}
