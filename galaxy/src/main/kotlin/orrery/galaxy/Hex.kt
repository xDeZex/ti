package orrery.galaxy

import kotlin.math.abs

/** A map position in axial coordinates; the centre of the galaxy is (0, 0). */
data class Hex(val q: Int, val r: Int) {
    val ring: Int get() = (abs(q) + abs(r) + abs(q + r)) / 2
}
