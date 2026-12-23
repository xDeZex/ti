package orrery.app.ui.combat

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.min
import orrery.app.ui.design.dim

/**
 * The numerals 1 to 10, measured once for every die of a lane, and "×1" to "×10" for the [times] that a die counts. They
 * grow with the die, not with the font scale.
 */
internal class DieNumerals(
    val large: List<TextLayoutResult>,
    val small: List<TextLayoutResult>,
    val times: List<TextLayoutResult>,
)

@Composable
internal fun rememberDieNumerals(size: Dp): DieNumerals {
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val style = MaterialTheme.typography.titleLarge
    val density = LocalDensity.current
    return remember(measurer, style, density, size) {
        DieNumerals(
            measurer.numerals(style, density, size * 0.54f),
            measurer.numerals(style, density, firstFaceSize(size) * 0.76f),
            measurer.numerals(style, density, firstFaceSize(size) * 0.76f, "×"),
        )
    }
}

private fun TextMeasurer.numerals(
    style: TextStyle,
    density: Density,
    height: Dp,
    sign: String = "",
): List<TextLayoutResult> {
    val font = with(density) { height.toSp() }
    return (1..FACES).map { measure("$sign$it", style.copy(fontSize = font, lineHeight = font), density = density) }
}

/** Readable, but on a small die not so large that it hides it. */
private fun firstFaceSize(die: Dp) = max(die * 0.42f, min(16.dp, die * 0.6f))

/**
 * A ten-sided die as [pose] says at the moment of drawing. Landed, a hit is full of light and a miss only an outline;
 * [rerolled] is the face it showed first, small at its upper corner; where it is [worth] more than one hit, the lower
 * corner says how many.
 */
internal fun Modifier.die(
    numerals: DieNumerals,
    colors: ColorScheme,
    worth: Int = 0,
    rerolled: Int? = null,
    pose: () -> DiePose,
): Modifier = drawWithCache {
    val shape = DieShape(size)
    val hit = worth > 0
    val first = firstFaceSize(size.width.toDp()).toPx()
    onDrawBehind {
        val now = pose()
        withTransform({
            translate(top = -now.lift * size.height)
            rotate(now.turn)
            scale(now.scale * now.width, now.scale)
        }) {
            val ink = when {
                !now.landed -> colors.onSurface
                hit -> colors.background
                else -> colors.dim
            }
            when {
                !now.landed -> shape.draw(this, colors.surfaceContainerHigh, colors.surfaceContainer, colors.outline)
                hit -> shape.draw(this, colors.onSurface, lerp(colors.onSurface, colors.background, 0.22f), null)
                else -> shape.draw(this, null, null, colors.outline)
            }
            // The numeral stands in the kite, whose middle is a little below that of the die.
            now.face?.let { numeral(numerals.large[it - 1], center + Offset(0f, size.height * 0.03f), ink) }
        }
        if (now.landed && rerolled != null) {
            val at = Offset(size.width * 0.95f, size.height * 0.1f)
            drawCircle(colors.surfaceContainerHighest, first / 2, at)
            drawCircle(colors.outline, first / 2, at, style = Stroke(1.dp.toPx()))
            numeral(numerals.small[rerolled - 1], at, colors.onSurface)
        }
        if (now.landed && worth > 1) {
            val at = Offset(size.width * 0.92f, size.height * 0.9f)
            drawCircle(colors.background, first * 0.62f, at)
            drawCircle(colors.onSurface, first * 0.62f, at, style = Stroke(1.dp.toPx()))
            numeral(numerals.times[minOf(worth, FACES) - 1], at, colors.onSurface)
        }
    }
}

/** [text] with its figures, not its line, in the middle of [at]. */
private fun DrawScope.numeral(text: TextLayoutResult, at: Offset, color: Color) {
    val figure = text.layoutInput.style.fontSize.toPx() * FIGURE_HEIGHT
    drawText(text, color, Offset(at.x - text.size.width / 2f, at.y + figure / 2 - text.firstBaseline))
}

private const val FACES = 10

/** Of Barlow Condensed's figures, in parts of the font size. */
private const val FIGURE_HEIGHT = 0.7f

/** The outline of the die seen from the front: a kite towards you, and the facets around it. */
private class DieShape(private val size: Size) {
    private val top = at(0f, -1f)
    private val bottom = at(0f, 1f)
    private val left = at(-0.72f, 0.34f)
    private val right = at(0.72f, 0.34f)
    private val chin = at(0f, 0.68f)
    private val outline = path(
        listOf(top, at(0.95f, -0.2f), at(0.95f, 0.3f), bottom, at(-0.95f, 0.3f), at(-0.95f, -0.2f)),
    )
    private val kite = path(listOf(top, right, chin, left))

    fun draw(scope: DrawScope, front: Color?, sides: Color?, line: Color?) = with(scope) {
        if (sides != null) drawPath(outline, sides)
        if (front != null) drawPath(kite, front)
        if (line != null) {
            val thin = Stroke(1.dp.toPx(), join = StrokeJoin.Round)
            drawPath(kite, line, alpha = 0.5f, style = thin)
            drawLine(line, chin, bottom, thin.width, alpha = 0.5f)
            drawLine(line, left, at(-0.95f, 0.3f), thin.width, alpha = 0.5f)
            drawLine(line, right, at(0.95f, 0.3f), thin.width, alpha = 0.5f)
            drawPath(outline, line, style = Stroke(1.5.dp.toPx(), join = StrokeJoin.Round))
        }
    }

    private fun at(x: Float, y: Float) = Offset(size.width / 2 * (1 + x), size.height / 2 * (1 + y))

    private fun path(corners: List<Offset>) = Path().apply {
        moveTo(corners[0].x, corners[0].y)
        corners.drop(1).forEach { lineTo(it.x, it.y) }
        close()
    }
}
