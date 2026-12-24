package orrery.app

private const val MOST = 8
private const val MOST_FROM_ONE = 2

/**
 * Connections that have not shown yet that they have the code. They are few, and none keeps another out: a new one
 * takes the place of the oldest, one from the same address first.
 */
internal class Strangers {
    private val wires = ArrayDeque<Wire>()

    /** Gives the one that has to go for [wire]. */
    fun add(wire: Wire): Wire? {
        val neighbours = wires.filter { it.from == wire.from }
        val oldest = when {
            neighbours.size >= MOST_FROM_ONE -> neighbours.first()
            wires.size >= MOST -> wires.first()
            else -> null
        }
        wires -= setOfNotNull(oldest)
        wires += wire
        return oldest
    }

    /** [wire] has shown that it has the code, or is closed. */
    fun remove(wire: Wire) {
        wires -= wire
    }
}
