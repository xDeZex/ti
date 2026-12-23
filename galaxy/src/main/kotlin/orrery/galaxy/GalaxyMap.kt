package orrery.galaxy

import orrery.catalog.Box

/** A board in ring order, the centre first. Empty only when there was no map to read. */
data class GalaxyMap(val spaces: List<Space>)

/** One board position. [tile] is the token as written, or null for an empty place or a home placeholder. */
data class Space(val index: Int, val hex: Hex, val tile: String?)

private val vacantTokens = setOf("0", "-1")
private val separators = Regex("[,\\s]+")

private val threeRings = hexes(rings = 3)
private val fourRings = hexes(rings = 4)

/**
 * Reads a map string: tokens outward ring by ring, each ring clockwise from the top. The centre may be
 * left out, and so may trailing empty places. The board has three rings, or four when the string needs
 * them; tokens beyond the fourth ring are dropped.
 */
fun Atlas.parseMapString(text: String): GalaxyMap {
    val tokens = text.split(separators).filter { it.isNotEmpty() }
    if (tokens.isEmpty()) return GalaxyMap(emptyList())

    val first = tokens.first()
    val braced = first.startsWith("{") && first.endsWith("}")
    val placed = if (braced || centres.any { it.id == first }) {
        listOf(first.removeSurrounding("{", "}")) + tokens.drop(1)
    } else {
        listOf(centre(Box.Base)) + tokens
    }
    val board = if (placed.size > threeRings.size) fourRings else threeRings
    return GalaxyMap(
        board.mapIndexed { index, hex ->
            Space(index, hex, placed.getOrNull(index)?.takeUnless { it in vacantTokens })
        },
    )
}

/** Every position out to [rings], in map string order. */
private fun hexes(rings: Int): List<Hex> {
    // The six sides of a ring, walked clockwise starting at its top corner.
    val sides = listOf(1 to 0, 0 to 1, -1 to 1, -1 to 0, 0 to -1, 1 to -1)
    return listOf(Hex(0, 0)) + (1..rings).flatMap { ring ->
        val steps = sides.flatMap { side -> List(ring) { side } }
        steps.runningFold(Hex(0, -ring)) { hex, (q, r) -> Hex(hex.q + q, hex.r + r) }.dropLast(1)
    }
}
