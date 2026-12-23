package orrery.catalog

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** The part of the game a [FactionNote] is a reminder for. */
@Serializable
enum class NoteTopic {
    @SerialName("actionCards")
    ActionCards,

    @SerialName("agenda")
    Agenda,

    @SerialName("combat")
    Combat,

    @SerialName("commandTokens")
    CommandTokens,

    @SerialName("commodities")
    Commodities,

    @SerialName("factionFlip")
    FactionFlip,

    @SerialName("fleetLimit")
    FleetLimit,

    @SerialName("initiative")
    Initiative,

    @SerialName("leaders")
    Leaders,

    @SerialName("map")
    Map,

    @SerialName("mecatol")
    Mecatol,

    @SerialName("production")
    Production,

    @SerialName("setup")
    Setup,

    @SerialName("status")
    Status,

    @SerialName("strategyCard")
    StrategyCard,

    @SerialName("technology")
    Technology,

    @SerialName("transactions")
    Transactions,

    @SerialName("turnOrder")
    TurnOrder,

    @SerialName("victoryPoints")
    VictoryPoints,
}

/** Something the table tends to forget about a faction. */
@Serializable
data class FactionNote(val affects: List<NoteTopic>, val text: String)
