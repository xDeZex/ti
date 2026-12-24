package orrery.app.ui.timeline

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.LocalExpanded
import orrery.app.ui.design.SeatGlyph
import orrery.app.ui.design.drawGlyph
import orrery.app.ui.design.playerColor
import orrery.game.PlayerColor
import orrery.game.Seat
import orrery.game.log.RoundScores

/**
 * A line per seat from 0 at the start to the end of each round, marked with the seat's glyph. The seats stand a little
 * apart sideways, so that equal scores do not hide one another. Each colour has its own dashes, so that a line can be
 * followed without telling the colours apart. The legend names them.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RoundChart(rounds: List<RoundScores>, seats: List<Seat>, target: Int) {
    val tints = seats.map { playerColor(it.color) }
    val grid = MaterialTheme.colorScheme.outlineVariant
    val labels = MaterialTheme.typography.labelLarge.copy(color = MaterialTheme.colorScheme.onSurface)
    val measurer = rememberTextMeasurer()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Canvas(Modifier.fillMaxWidth().height(if (LocalExpanded.current) 320.dp else 220.dp)) {
            val left = 28.dp.toPx()
            val top = 8.dp.toPx()
            val bottom = size.height - 24.dp.toPx()
            val step = (size.width - left) / (rounds.size + 0.5f)
            fun y(points: Int) = bottom - (bottom - top) * points / target

            for (points in 0..target step 2) {
                drawLine(grid, Offset(left, y(points)), Offset(size.width, y(points)), 1.dp.toPx())
                val text = measurer.measure("$points", labels)
                drawText(text, topLeft = Offset(0f, y(points) - text.size.height / 2))
            }
            val names = listOf("Start") + rounds.map { "R${it.round}" }
            names.forEachIndexed { index, name ->
                val text = measurer.measure(name, labels)
                val x = (left + step * (index + 0.25f) - text.size.width / 2)
                    .coerceIn(0f, size.width - text.size.width)
                drawText(text, topLeft = Offset(x, bottom + 4.dp.toPx()))
            }
            val apart = minOf(6.dp.toPx(), step / 2 / seats.size)
            seats.forEachIndexed { seatIndex, seat ->
                val shift = (seatIndex - (seats.size - 1) / 2f) * apart
                val line = listOf(0) + rounds.map { it.points[seat.id] ?: 0 }
                val dots = line.mapIndexed { index, points ->
                    Offset(left + step * (index + 0.25f) + shift, y(points))
                }
                val dashes = dashes(seat.color)
                dots.zipWithNext { from, to ->
                    drawLine(tints[seatIndex], from, to, 2.dp.toPx(), pathEffect = dashes)
                }
                dots.forEach { drawGlyph(seat.color, tints[seatIndex], it, 12.dp.toPx()) }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            seats.forEach { seat ->
                val byRound = rounds.joinToString { "${it.points[seat.id] ?: 0}" }
                Row(
                    Modifier.semantics(mergeDescendants = true) {
                        contentDescription = "${seat.name} by round: $byRound"
                    },
                    Arrangement.spacedBy(6.dp),
                    Alignment.CenterVertically,
                ) {
                    SeatGlyph(seat.color, Modifier.size(16.dp))
                    val tint = tints[seats.indexOf(seat)]
                    Canvas(Modifier.size(32.dp, 2.dp)) {
                        val middle = size.height / 2
                        drawLine(
                            tint,
                            Offset(0f, middle),
                            Offset(size.width, middle),
                            size.height,
                            pathEffect = dashes(seat.color),
                        )
                    }
                    Text(seat.name, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}

/** The dashes of the line of [color], as lengths of ink and gap in dp; null is unbroken. */
private fun Density.dashes(color: PlayerColor): PathEffect? {
    val lengths = when (color) {
        PlayerColor.Red -> return null
        PlayerColor.Blue -> floatArrayOf(8f, 4f)
        PlayerColor.Green -> floatArrayOf(2f, 3f)
        PlayerColor.Yellow -> floatArrayOf(12f, 3f, 2f, 3f)
        PlayerColor.Purple -> floatArrayOf(16f, 6f)
        PlayerColor.Black -> floatArrayOf(5f, 2f)
        PlayerColor.Orange -> floatArrayOf(8f, 3f, 2f, 3f, 2f, 3f)
        PlayerColor.Pink -> floatArrayOf(2f, 8f)
    }
    return PathEffect.dashPathEffect(FloatArray(lengths.size) { lengths[it] * density })
}
