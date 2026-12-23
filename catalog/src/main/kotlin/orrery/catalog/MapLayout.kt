package orrery.catalog

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
@JvmInline
value class MapLayoutId(val value: String)

/** A hex of a layout: the ring digit and the two-digit place in that ring, "000" for the centre. */
@Serializable
@JvmInline
value class MapPositionId(val value: String)

/** The board geometry for one player count. [positions] are in map string order, the centre first. */
@Serializable
data class MapLayout(
    val id: MapLayoutId,
    val playerCount: Int,
    val rings: Int,
    val sliceOrder: List<SliceSpot>,
    val positions: List<Position>,
    val seats: List<Place>,
) {
    /**
     * One hex, in cube coordinates. [ringIndex] counts clockwise from the top of the ring. [neighbours] holds six
     * entries in the order N, NE, SE, S, SW, NW, null where the board ends. [seat] is set on home positions only.
     */
    @Serializable
    data class Position(
        val mapIndex: Int,
        val id: MapPositionId,
        val ring: Int,
        val ringIndex: Int,
        val q: Int,
        val r: Int,
        val s: Int,
        val role: Role,
        val neighbours: List<MapPositionId?>,
        val seat: Int? = null,
    )

    /** A seat's place on the board; [seat] counts clockwise from the top and says nothing about the speaker. */
    @Serializable
    data class Place(
        val seat: Int,
        val homePositionId: MapPositionId,
        val homeMapIndex: Int,
        val slice: Map<SliceSpot, MapPositionId>,
    )

    @Serializable
    enum class Role {
        @SerialName("mecatol")
        Mecatol,

        @SerialName("home")
        Home,

        @SerialName("system")
        System,
    }

    /** A hex of a seat's slice, seen from that player's edge of the table facing the centre. */
    @Serializable
    enum class SliceSpot {
        @SerialName("left")
        Left,

        @SerialName("front")
        Front,

        @SerialName("right")
        Right,

        /** Between this seat and the next one clockwise. */
        @SerialName("leftEquidistant")
        LeftEquidistant,

        @SerialName("frontFar")
        FrontFar,
    }
}
