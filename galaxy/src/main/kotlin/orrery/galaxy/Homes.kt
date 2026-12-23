package orrery.galaxy

/**
 * The seat, 1 to 6, whose home place is at board position [index]; null elsewhere, on other boards and where
 * an ordinary system lies, as it can on a map for fewer players.
 */
fun GalaxyMap.seatAt(index: Int, atlas: Atlas): Int? {
    val seat = atlas.layout.homes.indexOf(index)
    if (spaces.size != atlas.layout.positions.size || seat < 0) return null
    val token = spaces[index].tile
    return (seat + 1).takeIf { token == null || atlas[token]?.homeFaction != null }
}
