package orrery.combat

import kotlin.random.Random
import kotlinx.serialization.Serializable

/** Hits of one volley. [heavy] ones go to non-fighter ships while there are any. */
internal data class Hits(val free: Int, val heavy: Int = 0) {
    val total get() = free + heavy
}

/** The possible results of one side's dice. Impossible ones are left out, so a side that cannot hit has one entry. */
internal class Volley private constructor(val hits: List<Hits>, val chances: DoubleArray) {
    val size get() = hits.size
    val misses get() = size == 1 && hits[0].total == 0

    fun sample(random: Random): Hits {
        var roll = random.nextDouble()
        for (i in 0 until size - 1) {
            roll -= chances[i]
            if (roll < 0) return hits[i]
        }
        return hits.last()
    }

    companion object {
        val none = of(certain, certain)

        /** Two independent counts of hits, given as the chance of 0, 1, 2... */
        fun of(free: DoubleArray, heavy: DoubleArray): Volley {
            val outcomes = free.indices.flatMap { f -> heavy.indices.map { h -> Hits(f, h) to free[f] * heavy[h] } }
                .filter { (_, chance) -> chance > 0 }
            return Volley(outcomes.map { it.first }, outcomes.map { it.second }.toDoubleArray())
        }
    }
}

/** No hits, for sure. */
internal val certain = doubleArrayOf(1.0)

/** The chance of 0, 1, 2... hits when both roll. */
internal operator fun DoubleArray.times(other: DoubleArray): DoubleArray {
    val sum = DoubleArray(size + other.size - 1)
    for (i in indices) for (j in other.indices) sum[i + j] += this[i] * other[j]
    return sum
}

internal fun DoubleArray.multiplied(factor: Int): DoubleArray =
    DoubleArray((size - 1) * factor + 1) { if (it % factor == 0) this[it / factor] else 0.0 }

/** The other side cancels up to [count] hits. */
internal fun DoubleArray.cancelled(count: Int): DoubleArray = DoubleArray(maxOf(size - count, 1)).also { left ->
    forEachIndexed { hits, chance -> left[maxOf(hits - count, 0)] += chance }
}

/** Extra hits for a die that shows [natural] or more before modifiers. */
@Serializable
data class Critical(val natural: Int, val hits: Int)

private const val FACES = 10

/** One die that hits when its face plus [bonus] is at least [hitsOn]. [reroll]: a miss is rolled once more. */
internal fun die(hitsOn: Int, bonus: Int, reroll: Boolean, critical: Critical? = null): DoubleArray {
    val once = DoubleArray(2 + (critical?.hits ?: 0))
    for (face in 1..FACES) {
        val hit = if (face + bonus >= hitsOn) 1 else 0
        val extra = if (critical != null && face >= critical.natural) critical.hits else 0
        once[hit + extra] += 1.0 / FACES
    }
    if (!reroll) return once
    return DoubleArray(once.size) { once[it] * once[0] + if (it == 0) 0.0 else once[it] }
}
