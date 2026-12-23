package orrery.game.agenda

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import orrery.game.SeatId

/** What a vote backs and what an agenda ends with. */
@Serializable
sealed interface Choice {
    @Serializable
    @SerialName("for")
    data object For : Choice

    @Serializable
    @SerialName("against")
    data object Against : Choice

    /** An elected player. */
    @Serializable
    @SerialName("player")
    data class Player(val seat: SeatId) : Choice

    /** An elected planet, law, objective or card, by name. */
    @Serializable
    @SerialName("named")
    data class Named(val name: String) : Choice
}
