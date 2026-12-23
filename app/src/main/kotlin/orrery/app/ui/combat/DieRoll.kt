package orrery.app.ui.combat

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/** What one die shows at one moment. Lengths are in parts of its size. */
internal data class DiePose(
    /** Null while it lies blank. */
    val face: Int?,
    val landed: Boolean,
    /** How far it is off the table. */
    val lift: Float = 0f,
    /** In degrees. */
    val turn: Float = 0f,
    /** How wide it looks: less than 1 as it tips over from one face to the next. */
    val width: Float = 1f,
    val scale: Float = 1f,
)

/** When each of [count] dice thrown at once lies still. All times are in milliseconds from the throw. */
internal class DieRoll(val count: Int) {
    val duration: Int = if (count == 0) 0 else minOf(FIRST + BOUNCE + (count - 1) * APART, LONGEST)

    /** When the die at [index] shows its face. They land in order, each a little longer after the one before. */
    fun lands(index: Int): Float {
        if (count < 2) return FIRST.toFloat()
        val place = index / (count - 1f)
        return FIRST + (duration - BOUNCE - FIRST) * place * (0.7f + 0.3f * place)
    }

    fun landed(time: Float): Int = (0 until count).count { lands(it) <= time }

    /** The die at [index], which will show [face]: until it lands it shows any other. */
    fun pose(index: Int, face: Int, time: Float): DiePose {
        val lands = lands(index)
        return when {
            time <= 0f -> DiePose(face = null, landed = false)
            time < lands -> rolling(index, face, time / lands, lands)
            else -> lying(face, ((time - lands) / BOUNCE).coerceAtMost(1f))
        }
    }

    private fun rolling(index: Int, face: Int, part: Float, lands: Float): DiePose {
        // Fast at first, slower towards the end; whole turns, tips and hops, so that it comes down upright.
        val spent = 1 - (1 - part).pow(1.5f)
        val turns = (lands / TURN).roundToInt() * if (index % 2 == 0) 1 else -1
        val tips = spent * (lands / TIP).roundToInt()
        val hops = part * (lands / HOP).roundToInt()
        return DiePose(
            face = otherThan(face, index, tips.toInt()),
            landed = false,
            lift = abs(sin(PI * hops)).toFloat() * (0.34f - 0.18f * part),
            turn = 360 * turns * spent,
            width = 0.6f + 0.4f * sin(PI * (tips % 1)).toFloat(),
        )
    }

    private fun lying(face: Int, bounce: Float) = DiePose(
        face = face,
        landed = true,
        lift = 0.12f * sin(PI * bounce).toFloat(),
        scale = 1 + 0.14f * (1 - bounce),
    )

    /** One of the nine other faces, a new one at every [tip]. */
    private fun otherThan(face: Int, index: Int, tip: Int): Int = (face + (index * 5 + tip * 4) % 9) % 10 + 1

    private companion object {
        const val FIRST = 1000
        const val BOUNCE = 200
        const val APART = 250
        const val LONGEST = 4000
        const val TURN = 700
        const val TIP = 95
        const val HOP = 420
    }
}

/** How a waiting die trembles at [phase], which runs from 0 to 1 again and again: sideways, upwards, and its turn. */
internal fun tremble(index: Int, phase: Float): DiePose {
    fun swing(times: Int, offset: Float) = sin(2 * PI * (times * phase + offset)).toFloat()
    return DiePose(
        face = null,
        landed = false,
        lift = 0.05f * swing(times = 9 + index % 3, offset = index * 0.37f),
        turn = 7 * swing(times = 7 + index % 4, offset = index * 0.23f),
    )
}
