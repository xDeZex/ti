package orrery.app.ui.design

import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.modifiers.TextAutoSizeLayoutScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/**
 * How large a name is where it may have little room: up to [most] on one line, down to the share [single] of it; then on
 * as many as [lines], from the share [stacked] down to [least], with every word whole; then on one line again, for a
 * single long word, and a little smaller if it must. A [tall] one takes the lines
 * whenever they make it larger. Cut only where that is too long as well. The text needs the same `maxLines`.
 */
data class NameSize(
    private val most: TextUnit,
    private val single: Float = 0.6f,
    private val stacked: Float = 0.66f,
    private val least: Float = 0.5f,
    private val lines: Int = 2,
    private val tall: Boolean = false,
) : TextAutoSize {
    override fun TextAutoSizeLayoutScope.getFontSize(constraints: Constraints, text: AnnotatedString): TextUnit {
        fun size(share: Float) = (most.value * share).sp
        fun fits(share: Float, lines: Int) = performLayout(constraints, text, size(share)).holds(lines)
        fun stacked() = steps(stacked, least).firstOrNull { fits(it, lines) }
        val row = steps(1f, single).firstOrNull { fits(it, 1) }
        val share = (if (tall) listOfNotNull(row, stacked()).maxOrNull() else row ?: stacked())
            ?: steps(single, least - 0.05f).firstOrNull { fits(it, 1) }
        return size(share ?: least)
    }
}

private fun steps(from: Float, to: Float) = generateSequence(from) { it - 0.05f }.takeWhile { it > to - 0.01f }

/** How high a line is at this [share] of the style's size and the player's font size, which enlarges small text more. */
@Composable
fun TextStyle.line(share: Float = 1f): Dp =
    with(LocalDensity.current) { (fontSize * share).toDp() * (lineHeight.value / fontSize.value) }

/** Whether all of it stands there on [lines] or fewer, no word broken and no hyphen at the start of a line. */
internal fun TextLayoutResult.holds(lines: Int): Boolean {
    val text = layoutInput.text
    return lineCount <= lines && !hasVisualOverflow && getLineEnd(lineCount - 1) == text.length &&
        !isLineEllipsized(lineCount - 1) &&
        (0 until lineCount - 1).map(::getLineEnd).none {
            text[it] == '-' || (text[it - 1].isLetterOrDigit() && text[it].isLetterOrDigit())
        }
}

/** With lines as far apart as its size asks for, also when a [NameSize] makes that smaller. */
fun TextStyle.forName(): TextStyle =
    if (lineHeight.isSp && fontSize.isSp) copy(lineHeight = (lineHeight.value / fontSize.value).em) else this

/** Whether text is so large that what stands beside a name goes under it. */
@Composable
fun isTextLarge(): Boolean = LocalDensity.current.fontScale > 1.5f
