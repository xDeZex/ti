package orrery.galaxy

import kotlin.random.Random
import kotlinx.serialization.Serializable
import orrery.catalog.Box
import orrery.catalog.Catalog
import orrery.catalog.DEFAULT_VP_TARGET
import orrery.catalog.Ruleset
import orrery.catalog.RulesetConfig
import orrery.catalog.SystemType

/** The boxes a draft takes tiles and factions from, besides the base game. */
@Serializable
data class Boxes(val pok: Boolean = true, val thundersEdge: Boolean = true) {
    /** Which content these boxes put on the table, as a game would have it. */
    internal fun ruleset(catalog: Catalog): Ruleset {
        // A draft has no points to win and no events, so only the boxes of the config say anything.
        val config = RulesetConfig(pok, thundersEdge, vpTarget = DEFAULT_VP_TARGET, galacticEvents = emptySet())
        return Ruleset(config, catalog)
    }
}

/**
 * Five tiles for one player, in the order of [orrery.catalog.MapLayout.sliceOrder]. [resources] and
 * [influence] are the sums over their planets; space stations are not planets.
 */
data class Slice(val tiles: List<String>, val resources: Int, val influence: Int) {
    val total: Int get() = resources + influence
}

/** The values every slice of a draft lies within. */
object SliceBand {
    val resources = 6..8
    val influence = 7..9
    val total = 14..16

    /** How far [slice] is outside the band; 0 inside it. */
    internal fun miss(slice: Slice): Int =
        resources.miss(slice.resources) + influence.miss(slice.influence) + total.miss(slice.total)

    private fun IntRange.miss(value: Int): Int = maxOf(first - value, value - last, 0)
}

const val SLICES = 6
private const val BLUE = 3
private const val RED = 2
private const val ATTEMPTS = 1000
private const val SWAPS = 3000

/** Six slices of three blue and two red tiles, no tile twice, each within [SliceBand]. */
fun Atlas.slices(boxes: Boxes, random: Random): List<Slice> {
    val ruleset = boxes.ruleset(catalog)
    fun pool(type: SystemType) = all.filter { it.type == type && ruleset.has(it.box) }.sortedBy { it.id }
    val blue = pool(SystemType.Blue).toMutableList()
    val red = pool(SystemType.Red).toMutableList()
    fun deal(index: Int) = blue.subList(index * BLUE, (index + 1) * BLUE) + red.subList(index * RED, (index + 1) * RED)
    fun miss() = (0 until SLICES).sumOf { SliceBand.miss(slice(deal(it))) }

    // Deal at random, then swap tiles for as long as that brings the slices no further from the band.
    repeat(ATTEMPTS) {
        blue.shuffle(random)
        red.shuffle(random)
        var current = miss()
        var swaps = 0
        while (current > 0 && swaps++ < SWAPS) {
            // The second tile may be one that no slice holds.
            val useBlue = random.nextInt(BLUE + RED) < BLUE
            val pool = if (useBlue) blue else red
            val a = random.nextInt(SLICES * if (useBlue) BLUE else RED)
            val b = random.nextInt(pool.size)
            pool.swap(a, b)
            val next = miss()
            if (next <= current) current = next else pool.swap(a, b)
        }
        if (current == 0) return (0 until SLICES).map { slice(deal(it).shuffled(random)) }
    }
    error("no slices within the band for $boxes")
}

private fun slice(tiles: List<Tile>): Slice {
    val planets = tiles.flatMap { it.planets }
    return Slice(tiles.map { it.id }, planets.sumOf { it.resources }, planets.sumOf { it.influence })
}

private fun <T> MutableList<T>.swap(a: Int, b: Int) {
    this[a] = this[b].also { this[b] = this[a] }
}
