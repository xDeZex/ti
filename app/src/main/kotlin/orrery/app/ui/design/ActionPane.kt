package orrery.app.ui.design

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * The game on the screen drops every act, so none is offered and no hint asks for one. What only leads elsewhere stays.
 */
val LocalReadOnly = compositionLocalOf { false }

/**
 * [act], or nothing where the game is only looked at. A row, tile, chip, segment, switch or stepper given nothing shows
 * what it shows and takes no tap; what would be left saying nothing is not put up at all.
 */
@Composable
fun <T> unlessReadOnly(act: T): T? = act.takeUnless { LocalReadOnly.current }

/** What the dock is built of: things to play above, and the act that moves the evening on below. */
interface DockScope {
    /** Equally wide tiles on one line, or on two where one would be too narrow to read. */
    @Composable
    fun Tiles(content: @Composable RowScope.() -> Unit)

    /** The brass button, with what else could be done instead of it to its left. */
    @Composable
    fun Acts(secondary: (@Composable () -> Unit)?, primary: @Composable () -> Unit)
}

/**
 * [content] scrolls, and what can be done now stays in reach in the [dock] below it. [hint] says what the dock waits
 * for; it is shown also without a dock. While [busy], as after a handover, the dock takes no taps, so that a double
 * tap cannot act for the next player. [head] stays above what scrolls: whose turn it is must not leave the screen.
 * Content that fits itself to the height it gets, such as a drawing, does not scroll ([scrolls]). A game that is only
 * looked at has neither dock nor hint, unless the dock only [leads] to another screen. [aside] is a small act that can be
 * done at any time, at the end of the hint's line. [edge] is the space above and below what scrolls.
 */
@Composable
fun ActionPane(
    dock: (@Composable DockScope.() -> Unit)?,
    hint: String? = null,
    busy: Boolean = false,
    head: (@Composable () -> Unit)? = null,
    scrolls: Boolean = true,
    leads: Boolean = false,
    aside: (@Composable () -> Unit)? = null,
    edge: Dp = if (LocalLow.current) 8.dp else 16.dp,
    content: @Composable ColumnScope.(expanded: Boolean) -> Unit,
) = Column(Modifier.fillMaxSize()) {
    val scroll = rememberScrollState()
    // The space under the last group is nothing to scroll to.
    val below = with(LocalDensity.current) { edge.roundToPx() }
    // The dock is measured first: where there is not room for all, it is the head that gets less, never the button.
    Column(Modifier.weight(1f)) {
        if (head != null) {
            Box(Modifier.padding(start = sideMargin(), end = sideMargin(), top = edge, bottom = 4.dp)) { head() }
        }
        val expanded = LocalExpanded.current
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .then(if (scrolls) Modifier.verticalScroll(scroll) else Modifier)
                .padding(horizontal = sideMargin(), vertical = edge),
            Arrangement.spacedBy(24.dp),
        ) { content(expanded) }
    }
    if ((dock != null || hint != null || aside != null) && (leads || !LocalReadOnly.current)) {
        Dock(dock, hint, aside, busy, continues = { scrolls && scroll.maxValue - scroll.value > below })
    }
}

@Composable
private fun Dock(
    dock: (@Composable DockScope.() -> Unit)?,
    hint: String?,
    aside: (@Composable () -> Unit)?,
    busy: Boolean,
    continues: () -> Boolean,
) {
    val around = Modifier
        .fillMaxWidth()
        .grouped()
        .deaf(busy)
        .background(MaterialTheme.colorScheme.surfaceContainerLow)
        .continuing(continues)
        .padding(
            start = sideMargin(),
            end = sideMargin(),
            top = if (aside == null ||
                LocalLow.current
            ) {
                12.dp
            } else {
                4.dp
            },
            bottom = 8.dp,
        )
    val gap = Arrangement.spacedBy(8.dp)
    if (LocalLow.current) {
        Row(around, gap, Alignment.CenterVertically) {
            if (hint != null) Text(hint, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            aside?.invoke()
            if (dock != null) LowDock(this).dock()
        }
    } else {
        Column(around, gap) {
            val said = @Composable { if (hint != null) Text(hint, style = MaterialTheme.typography.bodyMedium) }
            if (aside != null) HintOrAbove(aside, said) else said()
            if (dock != null) HighDock.dock()
        }
    }
}

/** The [hint], and at its end the act [aside], which stands in the same place without one. */
@Composable
internal fun HintLine(aside: @Composable () -> Unit, modifier: Modifier = Modifier, hint: @Composable () -> Unit) =
    Row(modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { hint() }
        aside()
    }

/**
 * As [HintLine], unless [aside] leaves the hint so little width that it would be higher than it and take less than
 * half the line: then the hint has a line of its own, above.
 */
@Composable
private fun HintOrAbove(aside: @Composable () -> Unit, hint: @Composable () -> Unit) = Layout(
    contents = listOf(
        hint,
        {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                aside()
            }
        },
    ),
    modifier = Modifier.fillMaxWidth(),
) { (said, acts), constraints ->
    val width = constraints.maxWidth
    val gap = 8.dp.roundToPx()
    val act = acts.single().measure(Constraints(maxWidth = width))
    val left = (width - act.width - gap).coerceAtLeast(0)
    val words = said.singleOrNull()
    val beside = words == null || left >= width / 2 || words.maxIntrinsicHeight(left) <= act.height
    val text = words?.measure(Constraints(maxWidth = if (beside) left else width))
    val above = if (beside) 0 else text!!.height
    val line = if (beside) maxOf(text?.height ?: 0, act.height) else act.height
    layout(width, above + line) {
        text?.placeRelative(0, if (beside) Alignment.CenterVertically.align(text.height, line) else 0)
        act.placeRelative(width - act.width, above + Alignment.CenterVertically.align(act.height, line))
    }
}

private object HighDock : DockScope {
    @Composable
    override fun Tiles(content: @Composable RowScope.() -> Unit) = TileLines(Modifier.fillMaxWidth(), content)

    @Composable
    override fun Acts(secondary: (@Composable () -> Unit)?, primary: @Composable () -> Unit) =
        ActLine(Modifier.fillMaxWidth(), secondary, primary)
}

/** Everything on one line: a phone on its side has no height for a second. */
private class LowDock(private val row: RowScope) : DockScope {
    @Composable
    override fun Tiles(content: @Composable RowScope.() -> Unit) = TileLines(with(row) { Modifier.weight(1f) }, content)

    @Composable
    override fun Acts(secondary: (@Composable () -> Unit)?, primary: @Composable () -> Unit) =
        ActLine(with(row) { Modifier.weight(1f) }, secondary, primary)
}

/** Below this a tile's title breaks in every word. */
private val NarrowTile = 140.dp

@Composable
private fun TileLines(modifier: Modifier, content: @Composable RowScope.() -> Unit) = Row(modifier) {
    val row = this
    Layout({ content(row) }, Modifier.weight(1f)) { tiles, constraints ->
        val gap = 8.dp.roundToPx()
        val width = constraints.maxWidth

        fun share(count: Int) = ((width - gap * (count - 1)) / count).coerceAtLeast(0)

        val each = tiles.size.coerceAtLeast(1)
        val across = if (share(each) >= NarrowTile.roundToPx()) each else (each + 1) / 2
        val wide = share(across)
        val lines = tiles.chunked(across).map { line ->
            val high = line.maxOf { it.maxIntrinsicHeight(wide) }
            line.map { it.measure(Constraints.fixed(wide, high)) }
        }
        val height = lines.sumOf { it.first().height } + gap * (lines.size - 1).coerceAtLeast(0)
        layout(width, height) {
            var top = 0
            lines.forEach { line ->
                line.forEachIndexed { index, tile -> tile.placeRelative(index * (wide + gap), top) }
                top += line.first().height + gap
            }
        }
    }
}

/**
 * Each fills its share, whatever its own modifier says, and is as high as the other. In a narrow dock the smaller share
 * grows to its longest word rather than breaking it.
 */
@Composable
private fun ActLine(modifier: Modifier, secondary: (@Composable () -> Unit)?, primary: @Composable () -> Unit) = Layout(
    {
        if (secondary != null) Box(propagateMinConstraints = true) { secondary() }
        Box(propagateMinConstraints = true) { primary() }
    },
    modifier,
) { acts, constraints ->
    val gap = 8.dp.roundToPx()
    val whole = constraints.maxWidth
    val widths = if (acts.size == 1) {
        listOf(whole)
    } else {
        val room = whole - gap
        val less = maxOf((room * 2 / 7f).roundToInt(), acts[0].minIntrinsicWidth(Constraints.Infinity))
            .coerceAtMost(room / 2)
        listOf(less, room - less)
    }
    val height = acts.zip(widths).maxOf { (act, width) -> act.minIntrinsicHeight(width) }
    val placed = acts.zip(widths).map { (act, width) -> act.measure(Constraints.fixed(width, height)) }
    layout(whole, height) {
        placed.first().placeRelative(0, 0)
        placed.drop(1).forEach { it.placeRelative(widths[0] + gap, 0) }
    }
}

/** Takes the taps before anything inside sees them. */
internal fun Modifier.deaf(busy: Boolean): Modifier = pointerInput(busy) {
    if (!busy) return@pointerInput
    awaitPointerEventScope {
        while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
    }
}

/** A line and a small chevron on the upper edge while there is more to scroll to below it. */
@Composable
private fun Modifier.continuing(continues: () -> Boolean): Modifier {
    val colors = MaterialTheme.colorScheme
    return drawBehind {
        if (!continues()) return@drawBehind
        drawRect(colors.outline, Offset.Zero, Size(size.width, 1.dp.toPx()))
        val half = 6.dp.toPx()
        val chevron = Path().apply {
            moveTo(center.x - half, 3.dp.toPx())
            lineTo(center.x, 8.dp.toPx())
            lineTo(center.x + half, 3.dp.toPx())
        }
        drawPath(chevron, colors.onSurface, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
