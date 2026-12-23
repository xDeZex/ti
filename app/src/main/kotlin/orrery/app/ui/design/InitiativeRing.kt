package orrery.app.ui.design

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
    val step = if (order.isEmpty()) 0f else 360f / order.size
    val spot = rememberSpot(order.indexOfFirst { it.id == active }, step)
    val after = order.firstOrNull { it.id == next }?.let { ", then ${it.name}" }.orEmpty()
    Canvas(modifier.size(96.dp).semantics { contentDescription = turn + after }) {
        if (order.isEmpty()) return@Canvas
        val radius = size.minDimension / 2
        val band = radius * 0.17f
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
                // Its arc is drawn last, over those it moves across.
                seat.id == active -> Unit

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
        if (order.any { it.id == active }) {
            drawArc(
                colors.primary,
                -90f + spot.value - sweep / 2,
                sweep,
                useCenter = false,
                topLeft = square(middle).topLeft,
                size = Size(middle * 2, middle * 2),
                style = Stroke(band),
            )
        }
    }
}

/** The active seat's angle from the top, which goes the short way round when the turn moves on. */
@Composable
private fun rememberSpot(place: Int, step: Float): Animatable<Float, AnimationVector1D> {
    val spot = remember { Animatable(place * step) }
    var before by remember { mutableIntStateOf(place) }
    LaunchedEffect(place, step) {
        val nobody = before < 0
        before = place
        if (place < 0) return@LaunchedEffect
        val aim = place * step
        if (nobody) {
            spot.snapTo(aim)
        } else if (spot.value != aim) {
            val turn = (aim - spot.value + 180f).mod(360f) - 180f
            spot.animateTo(spot.value + turn, tween(HANDOVER_MILLIS))
            spot.snapTo(aim)
        }
    }
    return spot
}
