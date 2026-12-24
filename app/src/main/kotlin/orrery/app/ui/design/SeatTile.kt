package orrery.app.ui.design

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import orrery.game.Seat

/**
 * A player at a glance, to read and not to tap. The brass frame marks the [active] seat; a [passed] one loses its
 * ground. Under the name stand [detail] and, before it and large enough to be read from the far side of the table,
 * that the seat has passed, is eliminated or is [next]; [below] stands under the whole row. An eliminated seat is
 * [out]: it looks like a passed one.
 */
@Composable
fun SeatTile(
    seat: Seat,
    active: Boolean,
    passed: Boolean,
    modifier: Modifier = Modifier,
    detail: String? = null,
    out: Boolean = false,
    next: Boolean = false,
    below: (@Composable () -> Unit)? = null,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    val expanded = LocalExpanded.current
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    Surface(
        modifier.semantics { selected = active },
        shape = MaterialTheme.shapes.medium,
        color = if (passed || out) colors.surface else colors.surfaceContainerLow,
        border = when {
            active -> BorderStroke(4.dp, colors.primary)

            passed || out -> BorderStroke(1.dp, colors.outline)

            // By day the group ground alone hardly shows.
            else -> itemLine()
        },
    ) {
        BoxWithConstraints(propagateMinConstraints = true) {
            // Beside a short edge of the table the glyph and the margins give way, so that the name is whole.
            val narrow = maxWidth < if (expanded) NarrowExpanded else NarrowCompact
            val glyph = if (expanded) 40.dp else 28.dp
            Column(verticalArrangement = Arrangement.SpaceBetween) {
                Row(
                    Modifier.heightIn(min = touchTarget()).padding(if (narrow) 8.dp else 16.dp, 8.dp),
                    Arrangement.spacedBy(if (narrow) 8.dp else 12.dp),
                    Alignment.CenterVertically,
                ) {
                    SeatGlyph(seat.color, Modifier.size(if (narrow) glyph * 0.6f else glyph))
                    Column(Modifier.weight(1f)) {
                        val style = if (expanded) type.displaySmall else type.titleLarge
                        Text(
                            seat.name,
                            // Beside an edge of the table a tile is narrow: smaller is better than cut.
                            autoSize = TextAutoSize.StepBased(style.fontSize * 0.6f, style.fontSize, 1.sp),
                            color = if (passed || out) colors.dim else colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = style,
                        )
                        val state = when {
                            out -> "Eliminated"
                            passed -> "Passed"
                            next -> "Next"
                            else -> null
                        }
                        if (state != null || detail != null) Standing(state, detail)
                    }
                    trailing()
                }
                below?.invoke()
            }
        }
    }
}

/** A tile narrower than this has no width to spare around a name. */
private val NarrowExpanded = 320.dp
private val NarrowCompact = 160.dp

/** What holds for the seat, large, and the [detail] beside it, which is what gives way where the tile is narrow. */
@Composable
private fun Standing(state: String?, detail: String?) = Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    val type = MaterialTheme.typography
    if (state != null) {
        val style = if (LocalExpanded.current) {
            type.headlineLarge
        } else {
            type.titleMedium.copy(
                fontWeight = FontWeight.Bold,
            )
        }
        Text(state, Modifier.alignByBaseline(), maxLines = 1, style = style)
    }
    if (detail != null) Text(detail, Modifier.alignByBaseline(), maxLines = 1, style = type.bodyMedium)
}
