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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import orrery.game.Seat

/** Small enough for two lines to leave a phone's tile no higher than its touch target asks for with what is under it. */
private const val NAME_IN_TWO_LINES = 0.6f

/** How high the name is with what stands under it: the time alone in the [active] tile, a word as well in others. Rounding is allowed for. */
@Composable
internal fun seatTileHeight(active: Boolean): Dp {
    val type = MaterialTheme.typography
    val expanded = LocalExpanded.current
    val name = if (expanded) type.displaySmall else type.titleLarge
    val under = when {
        active -> type.bodyMedium
        expanded -> type.headlineLarge
        else -> type.titleMedium
    }
    return name.line(NAME_IN_TWO_LINES) * 2 + under.line() + if (expanded) 18.dp else 12.dp
}

/**
 * A player at a glance, to read and not to tap. The brass frame marks the [active] seat; a [passed] one loses its
 * ground. Under the name stand [detail] and, before it and large enough to be read from the far side of the table,
 * that the seat has passed, is eliminated or is [next]; [below] stands under the whole row. An eliminated seat is
 * [out]: it looks like a passed one. A [narrow] one gives the name what width there is. TalkBack reads all but [below] as one
 * thing, [spoken]. [underGlyph] is there because beside the name there is no width for it.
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
    narrow: Boolean = false,
    spoken: String = seat.name,
    brief: String? = detail,
    underGlyph: @Composable () -> Unit = {},
    below: (@Composable () -> Unit)? = null,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    val expanded = LocalExpanded.current
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    Surface(
        modifier.onTurn(active),
        shape = MaterialTheme.shapes.medium,
        color = if (passed || out) colors.surface else colors.surfaceContainerLow,
        border = when {
            active -> BorderStroke(4.dp, colors.primary)

            // Quieter than the frame of whoever has the turn, and than the ground of who is still in the round.
            passed || out -> BorderStroke(1.dp, colors.outlineVariant)

            // By day the group ground alone hardly shows.
            else -> itemLine()
        },
    ) {
        Column(verticalArrangement = Arrangement.SpaceBetween) {
            Row(
                Modifier
                    .semantics(mergeDescendants = true) { contentDescription = spoken }
                    .heightIn(min = touchTarget())
                    .padding(
                        horizontal = if (expanded) {
                            16.dp
                        } else if (narrow) {
                            8.dp
                        } else {
                            12.dp
                        },
                        vertical = if (expanded) 8.dp else 5.dp,
                    ),
                Arrangement.spacedBy(
                    if (expanded) {
                        12.dp
                    } else if (narrow) {
                        6.dp
                    } else {
                        8.dp
                    },
                ),
                Alignment.CenterVertically,
            ) {
                Column(Modifier, Arrangement.spacedBy(2.dp), Alignment.CenterHorizontally) {
                    SeatGlyph(
                        seat.color,
                        Modifier.size(
                            if (expanded) {
                                40.dp
                            } else if (narrow) {
                                20.dp
                            } else {
                                28.dp
                            },
                        ),
                    )
                    underGlyph()
                }
                Column(Modifier.weight(1f)) {
                    val style = if (expanded) type.displaySmall else type.titleLarge
                    Text(
                        seat.name,
                        // Beside an edge of the table a tile is narrow: smaller is better than cut.
                        autoSize = NameSize(style.fontSize, stacked = NAME_IN_TWO_LINES),
                        color = if (passed || out) colors.dim else colors.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = style.forName(),
                    )
                    val state = when {
                        out -> "Eliminated"
                        passed -> "Passed"
                        next -> "Next"
                        else -> null
                    }
                    if (state != null || detail != null) Standing(state, detail, brief ?: detail)
                }
                trailing()
            }
            below?.invoke()
        }
    }
}

/**
 * What holds for the seat, large, and the [detail] beside it, which is what gives way where the tile is narrow: [brief]
 * is written where the whole has no room.
 */
@Composable
private fun Standing(state: String?, detail: String?, brief: String?) =
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
        if (detail != null) {
            val measurer = rememberTextMeasurer()
            BoxWithConstraints(Modifier.alignByBaseline()) {
                val style = type.bodyMedium
                val fits = measurer.measure(detail, style, softWrap = false).size.width <= constraints.maxWidth
                Text(if (fits) detail else brief.orEmpty(), maxLines = 1, style = style)
            }
        }
    }
