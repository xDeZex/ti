package orrery.game

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import orrery.catalog.FactionId

@Serializable
enum class PlayerColor {
    @SerialName("red")
    Red,

    @SerialName("blue")
    Blue,

    @SerialName("green")
    Green,

    @SerialName("yellow")
    Yellow,

    @SerialName("purple")
    Purple,

    @SerialName("black")
    Black,

    @SerialName("orange")
    Orange,

    @SerialName("pink")
    Pink,
}

@Serializable
data class Seat(val id: SeatId, val name: String, val color: PlayerColor, val faction: FactionId? = null)
