package orrery.app.ui.design

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** The corner of a group, and of a tile or an outline in it: `shapes.medium`, for what is drawn by hand. */
private val Corner = 12.dp

private val Seam = 1.dp

internal val ColorScheme.isDay: Boolean get() = background.luminance() > 0.5f

/** Text that steps back, as of a player who has passed; it still reads 4.5 to 1 on every ground. */
internal val ColorScheme.dim: Color get() = onSurface.copy(alpha = DIM)

internal const val DIM = 0.7f

/** What cannot be used now. */
internal const val FAINT = 0.45f

/** By day white on cream is too little to tell what can be tapped, so it has a line as well. */
@Composable
@ReadOnlyComposable
internal fun itemLine(): BorderStroke? =
    MaterialTheme.colorScheme.run { if (isDay) BorderStroke(1.dp, outlineVariant) else null }

/** The outline of what is chosen: quieter than brass, clearer than a tone. */
@Composable
@ReadOnlyComposable
internal fun chosenLine(): BorderStroke = BorderStroke(2.dp, MaterialTheme.colorScheme.onSurface)

@Composable
@ReadOnlyComposable
internal fun activeLine(): BorderStroke = BorderStroke(3.dp, MaterialTheme.colorScheme.primary)

/** A thing to tap that has its own rounded ground, such as a tile or a chip. */
@Composable
internal fun Modifier.tile(
    selected: Boolean = false,
    ground: Color = MaterialTheme.colorScheme.surfaceContainer,
    line: BorderStroke? = itemLine(),
): Modifier {
    val shape = MaterialTheme.shapes.medium
    val drawn = if (selected) chosenLine() else line
    return clip(shape)
        .background(if (selected) MaterialTheme.colorScheme.surfaceContainerHighest else ground)
        .then(if (drawn == null) Modifier else Modifier.border(drawn, shape))
}

/** The [Section] around a row, null where there is none. */
internal val LocalGroup = compositionLocalOf<Group?> { null }

/**
 * What a section and its rows know of each other. A row rounds its corners where it is the first or the last, and the
 * brass outline belongs to the group, so that it can move from one seat to the next.
 */
@Stable
internal class Group {
    /** Set when the group is placed, which is before its rows are. */
    var place: LayoutCoordinates? = null

    /** Top and bottom of the rows that have a key. */
    val rows = mutableStateMapOf<Any, IntRange>()
    var active by mutableStateOf<Any?>(null)
    var height by mutableIntStateOf(0)
        private set
    var seams by mutableStateOf(emptyList<Int>())
        private set

    /** One child under the other with a [Seam] between them, which it remembers for the drawing. */
    val arrangement = object : Arrangement.Vertical {
        override val spacing: Dp = Seam

        override fun Density.arrange(totalSize: Int, sizes: IntArray, outPositions: IntArray) {
            val gap = spacing.roundToPx()
            var top = 0
            sizes.forEachIndexed { index, size ->
                outPositions[index] = top
                top += size + gap
            }
            height = totalSize
            seams = outPositions.drop(1).map { it - gap }
        }
    }
}

private fun DrawScope.block(top: Float, bottom: Float, inset: Float, first: Boolean, last: Boolean): Path {
    val radius = CornerRadius(Corner.toPx() - inset)
    val above = if (first) radius else CornerRadius.Zero
    val below = if (last) radius else CornerRadius.Zero
    val area = Rect(inset, top + inset, size.width - inset, bottom - inset)
    return Path().apply { addRoundRect(RoundRect(area, above, above, below, below)) }
}

private fun DrawScope.outline(line: BorderStroke, top: Float, bottom: Float, first: Boolean, last: Boolean) {
    val width = line.width.toPx()
    drawPath(block(top, bottom, width / 2, first, last), line.brush, style = Stroke(width))
}

/** The ground of a [group], the background showing between its children, and the brass outline on the active row. */
@Composable
internal fun Modifier.groupGround(group: Group): Modifier {
    val colors = MaterialTheme.colorScheme
    val brass = activeLine()
    val aim = group.active?.let { group.rows[it] }
    val top = remember { Animatable(0f) }
    val bottom = remember { Animatable(0f) }
    var outlined by remember { mutableStateOf<Any?>(null) }
    LaunchedEffect(aim, group.active) {
        // Only from one seat to another: a row that grows or scrolls into being takes its outline with it at once.
        val moves = outlined != null && outlined != group.active
        outlined = if (aim == null) null else group.active
        if (aim == null) return@LaunchedEffect
        if (moves) {
            launch { top.animateTo(aim.first.toFloat(), tween(HANDOVER_MILLIS)) }
            bottom.animateTo(aim.last.toFloat(), tween(HANDOVER_MILLIS))
        } else {
            top.snapTo(aim.first.toFloat())
            bottom.snapTo(aim.last.toFloat())
        }
    }
    return clip(MaterialTheme.shapes.medium)
        .onPlaced { group.place = it }
        .drawWithContent {
            drawRect(colors.surfaceContainerLow)
            drawContent()
            group.seams.forEach { drawRect(colors.background, Offset(0f, it.toFloat()), Size(size.width, Seam.toPx())) }
            if (outlined != null) outline(brass, top.value, bottom.value, first = true, last = true)
        }
}

/**
 * The ground of a whole row. In a group it is flush with its neighbours, unless it is [rounded]; outside one it is
 * always rounded. With a [key] the group can put its outline on it.
 */
@Composable
internal fun Modifier.rowGround(
    ground: Color,
    line: BorderStroke?,
    rounded: Boolean = false,
    key: Any? = null,
): Modifier {
    val group = LocalGroup.current
    var top by remember { mutableIntStateOf(0) }
    val placed = if (group == null) {
        Modifier
    } else {
        Modifier.onGloballyPositioned { row ->
            val whole = group.place?.takeIf { it.isAttached } ?: return@onGloballyPositioned
            top = whole.localPositionOf(row, Offset.Zero).y.roundToInt()
            if (key != null) group.rows[key] = top..(top + row.size.height)
        }
    }
    return then(placed).drawWithContent {
        val first = rounded || group == null || top <= 0
        val last = rounded || group == null || top + size.height >= group.height
        drawPath(block(0f, size.height, 0f, first, last), ground)
        drawContent()
        // The row above has drawn the line between the two.
        if (line != null) {
            val from = if (first) 0f else -2 * line.width.toPx()
            clipRect { outline(line, from, size.height, first, last) }
        }
    }
}
