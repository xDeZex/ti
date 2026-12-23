package orrery.app.ui.design

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.dp
import orrery.game.PlayerColor

/**
 * The mark that goes with a player's colour, for those who cannot tell the colours apart.
 * It has no content description: the name stands beside it. A lone glyph gets one through [modifier].
 */
@Composable
fun SeatGlyph(color: PlayerColor, modifier: Modifier = Modifier) {
    val tint = playerColor(color)
    Canvas(modifier.defaultMinSize(24.dp, 24.dp)) { drawGlyph(color, tint, center, size.minDimension) }
}

/** The glyph of [player] in a square of [side] pixels around [center]; only its outline when not [filled]. */
internal fun DrawScope.drawGlyph(
    player: PlayerColor,
    tint: Color,
    center: Offset,
    side: Float,
    filled: Boolean = true,
) = translate(center.x - side / 2, center.y - side / 2) {
    val path = glyph(player, side)
    val line = Stroke(maxOf(side * 0.08f, 1.dp.toPx()))
    // Black cannot be a fill on ink: it is an outline with hatching.
    val hatched = player == PlayerColor.Black
    if (filled && !hatched) {
        drawPath(path, tint)
    } else {
        if (filled) {
            clipPath(path) {
                var x = -side
                while (x < side) {
                    drawLine(tint, Offset(x, side), Offset(x + side, 0f), line.width * 0.8f)
                    x += side * 0.2f
                }
            }
        }
        drawPath(path, tint, style = line)
    }
}

private fun glyph(player: PlayerColor, side: Float): Path {
    val path = Path()
    fun polygon(vararg points: Pair<Float, Float>) {
        points.forEachIndexed { index, (x, y) ->
            if (index == 0) path.moveTo(x * side, y * side) else path.lineTo(x * side, y * side)
        }
        path.close()
    }
    fun circle(radius: Float) = path.addOval(Rect(Offset(side / 2, side / 2), radius * side))
    when (player) {
        PlayerColor.Red -> polygon(0.5f to 0.06f, 0.96f to 0.88f, 0.04f to 0.88f)

        PlayerColor.Blue -> {
            path.fillType = PathFillType.EvenOdd
            circle(0.45f)
            circle(0.24f)
        }

        PlayerColor.Green -> polygon(0.04f to 0.36f, 0.96f to 0.36f, 0.96f to 0.64f, 0.04f to 0.64f)

        PlayerColor.Yellow -> polygon(
            0.35f to 0.05f,
            0.65f to 0.05f,
            0.65f to 0.35f,
            0.95f to 0.35f,
            0.95f to 0.65f,
            0.65f to 0.65f,
            0.65f to 0.95f,
            0.35f to 0.95f,
            0.35f to 0.65f,
            0.05f to 0.65f,
            0.05f to 0.35f,
            0.35f to 0.35f,
        )

        PlayerColor.Purple -> polygon(0.5f to 0.02f, 0.9f to 0.5f, 0.5f to 0.98f, 0.1f to 0.5f)

        PlayerColor.Black ->
            polygon(0.5f to 0.06f, 0.96f to 0.5f, 0.96f to 0.94f, 0.5f to 0.52f, 0.04f to 0.94f, 0.04f to 0.5f)

        PlayerColor.Orange -> polygon(0.12f to 0.12f, 0.88f to 0.12f, 0.88f to 0.88f, 0.12f to 0.88f)

        PlayerColor.Pink -> circle(0.34f)
    }
    return path
}
