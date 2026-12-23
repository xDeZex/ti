package orrery.app.ui.design

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import orrery.game.Seat
import orrery.game.SeatId

/**
 * The seats around a ring, clockwise from the top in turn [order]. The active seat has a filled brass arc,
 * the next one an outlined arc, and a passed seat sits inward with its glyph unfilled.
 */
@Composable
fun InitiativeRing(
    order: List<Seat>,
    active: SeatId?,
    next: SeatId?,
    passed: Set<SeatId>,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val tints = order.map { playerColor(it.color) }
    val turn = order.firstOrNull { it.id == active }?.let { "${it.name}'s turn" } ?: "No one's turn"
    val after = order.firstOrNull { it.id == next }?.let { ", then ${it.name}" }.orEmpty()
    Canvas(modifier.defaultMinSize(96.dp, 96.dp).semantics { contentDescription = turn + after }) {
        if (order.isEmpty()) return@Canvas
        val radius = size.minDimension / 2
        val band = radius * 0.17f
        val step = 360f / order.size
        val sweep = step - 6f
        val side = minOf(radius * 0.36f, radius * 1.1f * sin(PI / maxOf(order.size, 2)).toFloat())
        val seatRadius = radius - band - radius * 0.05f - side / 2
        val middle = radius - band / 2
        val line = 1.5.dp.toPx()

        fun square(r: Float) = Rect(center, r)
        order.forEachIndexed { index, seat ->
            val angle = -90f + index * step
            val start = angle - sweep / 2
            val out = seat.id in passed
            when {
                seat.id == active -> drawArc(
                    colors.primary,
                    start,
                    sweep,
                    useCenter = false,
                    topLeft = square(middle).topLeft,
                    size = Size(middle * 2, middle * 2),
                    style = Stroke(band),
                )

                seat.id == next -> {
                    val outline = Path().apply {
                        arcTo(square(radius - line / 2), start, sweep, forceMoveTo = true)
                        arcTo(square(radius - band), start + sweep, -sweep, forceMoveTo = false)
                        close()
                    }
                    drawPath(outline, colors.onSurface, style = Stroke(line))
                }

                !out -> drawArc(
                    colors.outline,
                    start,
                    sweep,
                    useCenter = false,
                    topLeft = square(middle).topLeft,
                    size = Size(middle * 2, middle * 2),
                    style = Stroke(line),
                )
            }
            val distance = if (out) seatRadius * 0.55f else seatRadius
            val radians = angle * PI / 180
            val at = center + Offset(cos(radians).toFloat(), sin(radians).toFloat()) * distance
            drawGlyph(seat.color, tints[index], at, if (out) side * 0.7f else side, filled = !out)
        }
    }
}
