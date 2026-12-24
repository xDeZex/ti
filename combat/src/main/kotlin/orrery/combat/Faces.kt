package orrery.combat

import orrery.catalog.RollType

internal const val FACES = 10

/** Which roll of which die it is. A ship's dice are numbered from 0, and so is each time that one is rolled [again]. */
internal data class Throw(
    val round: Int,
    val side: Side,
    val roll: RollType,
    val ship: Int,
    val die: Int,
    val again: Int = 0,
)

/**
 * The face that a die of the battle with this [seed] shows. It depends on nothing else, so that no other card, and no
 * step back, ever changes what a die has shown or will show.
 */
internal fun face(seed: Long, thrown: Throw): Int {
    val place = with(thrown) { listOf(round, side.ordinal, roll.ordinal, ship, die, again) }
    return place.fold(mixed(seed)) { all, part -> mixed(all + part) }.mod(FACES) + 1
}

/** One step of SplitMix64: neighbouring numbers come out as far apart as any. */
private fun mixed(value: Long): Long {
    var bits = value + -0x61c8864680b583ebL
    bits = (bits xor (bits ushr 30)) * -0x40a7b892e31b1a47L
    bits = (bits xor (bits ushr 27)) * -0x6b2fb644ecceee15L
    return bits xor (bits ushr 31)
}

/** The [Throw.ship] of dice that no ship rolls. */
private const val NO_SHIP = -1

/** The faces of the [Play.FreeRoll] at this [place] in [Fight.plays], or null where there is another play. */
fun Fight.freeRoll(place: Int): List<Int>? {
    val (round, _, play) = plays.getOrNull(place) ?: return null
    if (play !is Play.FreeRoll) return null
    // They go on from the last ones, so that a step back brings the same faces for the same dice.
    val before = plays.take(place).filter { it.round == round }.mapNotNull { it.play as? Play.FreeRoll }
        .filter { it.on == play.on }.sumOf { it.dice }
    return List(play.dice) { face(seed, Throw(round, play.on, RollType.Combat, NO_SHIP, before + it)) }
}
