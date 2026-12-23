package orrery.galaxy

import orrery.catalog.Box

/**
 * The tiles to take out of the boxes for a map, each listed once. [boxes] holds only the boxes that are
 * needed, in release order; [unknown] is the map's tokens that name no tile.
 */
data class PullList(val boxes: List<BoxPull>, val unknown: List<String>) {
    val count: Int get() = boxes.sumOf { it.ids.size }
}

/** The tile ids to take from one box, by number. */
data class BoxPull(val box: Box, val ids: List<String>)

private val idParts = Regex("""(\D*)(\d*)(.*)""")

private val byNumber = compareBy<String>(
    { idParts.matchEntire(it)?.groupValues?.get(1) },
    { idParts.matchEntire(it)?.groupValues?.get(2)?.toIntOrNull() },
    { it },
)

/** [aside] is the tiles that are needed but lie beside the board. */
fun GalaxyMap.pullList(atlas: Atlas, aside: List<String> = emptyList()): PullList {
    val tokens = spaces.mapNotNull { it.tile } + aside
    val boxes = tokens.mapNotNull { atlas[it] }
        .distinctBy { it.id }
        .groupBy { it.box }
        .map { (box, inBox) -> BoxPull(box, inBox.map { it.id }.sortedWith(byNumber)) }
        .sortedBy { it.box }
    return PullList(boxes, tokens.filter { atlas[it] == null }.distinct())
}
