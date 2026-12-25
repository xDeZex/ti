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
import kotlin.math.abs
import orrery.app.ui.design.dim
import orrery.combat.RolledDie

/**
 * The numerals 1 to 10, measured once for every die of a lane, those for the [times] that a die counts, and for what was
 * put on it. They grow with the die, not with the font scale.
 */
internal class DieNumerals(
    val large: List<TextLayoutResult>,
    val small: List<TextLayoutResult>,
    val times: List<TextLayoutResult>,
    val plus: List<TextLayoutResult>,
    val minus: List<TextLayoutResult>,
)

@Composable
internal fun rememberDieNumerals(size: Dp): DieNumerals {
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val style = MaterialTheme.typography.titleLarge
    val density = LocalDensity.current
    return remember(measurer, style, density, size) {
        val small = firstFaceSize(size) * 0.76f
        DieNumerals(
            measurer.numerals(style, density, size * 0.54f),
            measurer.numerals(style, density, small),
            measurer.numerals(style, density, small, "×"),
            measurer.numerals(style, density, small, "+"),
            measurer.numerals(style, density, small, "−"),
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
 * A ten-sided die as [pose] says at the moment of drawing. Landed, a hit is full of light and a miss only an outline.
 * What else there is to know of the [rolled] one stands small at its corners: the face it showed first at the upper one,
 * how many hits it makes, if more than one, at the lower, and what was put on it across from that. A [tint] is the colour
 * of who rolls it: it says so while it moves and where it hits.
 */
internal fun Modifier.die(
    numerals: DieNumerals,
    colors: ColorScheme,
    rolled: RolledDie? = null,
    hit: Boolean = (rolled?.worth ?: 0) > 0,
    tint: Color? = null,
    pose: () -> DiePose,
): Modifier = drawWithCache {
    val shape = DieShape(size)
    val worth = rolled?.worth ?: 0
    val rerolled = rolled?.rerolled
    val plus = rolled?.plus ?: 0
    val first = firstFaceSize(size.width.toDp()).toPx()
    val front = colors.surfaceContainerHigh.tinted(tint, 0.3f)
    val sides = colors.surfaceContainer.tinted(tint, 0.15f)
    val full = tint ?: colors.onSurface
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
                !now.landed -> shape.draw(this, front, sides, tint ?: colors.outline)
                hit -> shape.draw(this, full, lerp(full, colors.background, 0.22f), null)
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
            corner(numerals.times[minOf(worth, FACES) - 1], at, first * 0.62f, colors)
        }
        if (now.landed && plus != 0) {
            val sums = if (plus > 0) numerals.plus else numerals.minus
            val at = Offset(size.width * 0.08f, size.height * 0.9f)
            corner(sums[minOf(abs(plus), FACES) - 1], at, first * 0.62f, colors)
        }
    }
}

private fun Color.tinted(tint: Color?, share: Float) = if (tint == null) this else lerp(this, tint, share)

/** What a corner of the die says: [text] in a ring. */
private fun DrawScope.corner(text: TextLayoutResult, at: Offset, radius: Float, colors: ColorScheme) {
    drawCircle(colors.background, radius, at)
    drawCircle(colors.onSurface, radius, at, style = Stroke(1.dp.toPx()))
    numeral(text, at, colors.onSurface)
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
