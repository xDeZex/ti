package orrery.app

private const val MOST = 32
private const val MOST_FROM_ONE = 2

/**
 * Connections that have not shown yet that they have the code. They are few, and none keeps another out: a new one
 * takes the place of the oldest, one from the same address first. Among those, one that has not sent its hello goes
 * before one that has: a guest sends it at once.
 */
internal class Strangers {
    private val wires = ArrayDeque<Wire>()

    private val spoken = mutableSetOf<Wire>()

    /** Gives the one that has to go for [wire]. */
    fun add(wire: Wire): Wire? {
        val neighbours = wires.filter { it.from == wire.from }
        val oldest = when {
            neighbours.size >= MOST_FROM_ONE -> neighbours.firstToGo()
            wires.size >= MOST -> wires.firstToGo()
            else -> null
        }
        oldest?.let(::remove)
        wires += wire
        return oldest
    }

    /** [wire] has sent its hello. */
    fun heard(wire: Wire) {
        if (wire in wires) spoken += wire
    }

    /** [wire] has shown that it has the code, or is closed. */
    fun remove(wire: Wire) {
        wires -= wire
        spoken -= wire
    }

    private fun List<Wire>.firstToGo() = firstOrNull { it !in spoken } ?: first()
}
