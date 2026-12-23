package orrery.galaxy

import orrery.catalog.Box

/** The board a finished draft gives. [aside] is the tiles that lie beside the board. */
data class DraftResult(val mapString: String, val aside: List<String>)

/**
 * The board, or null while picks are missing. The map string writes every position around the centre; the
 * centre itself only when it is not Mecatol Rex's usual tile.
 */
fun Draft.result(atlas: Atlas): DraftResult? {
    if (!complete) return null
    val board = MutableList(atlas.layout.positions.size) { "0" }
    val nexus = listOfNotNull(atlas.nexus.takeIf { settings.boxes.pok })
    val homes = atlas.layout.homes
    val slicePlaces = atlas.layout.slicePlaces
    val factionAside = (0 until PLAYERS).mapNotNull { player ->
        val hand = hand(player)
        val faction = checkNotNull(hand.faction)
        val seat = checkNotNull(hand.position) - 1
        board[homes[seat]] = checkNotNull(homeOf(faction)?.homeTile)
        slicePlaces[seat].zip(slices[checkNotNull(hand.slice)].tiles).forEach { (place, tile) ->
            board[place] = tile
        }
        faction.asideTile
    }
    val centre = if (settings.boxes.thundersEdge) "{${atlas.centre(Box.ThundersEdge)}}" else null
    val mapString = (listOfNotNull(centre) + board.drop(1)).joinToString(" ")
    return DraftResult(mapString, nexus + factionAside)
}
