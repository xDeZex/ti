package orrery.app.ui.design

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import orrery.game.Seat

/**
 * A player at a glance. The brass frame marks the [active] seat; a [passed] one loses its ground. [detail] stands
 * under the name, [below] under the whole row. An eliminated seat is [out]: it looks like a passed one and says so.
 */
@Composable
fun SeatTile(
    seat: Seat,
    active: Boolean,
    passed: Boolean,
    modifier: Modifier = Modifier,
    detail: String? = null,
    out: Boolean = false,
    below: (@Composable () -> Unit)? = null,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    val expanded = LocalExpanded.current
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    Surface(
        modifier.semantics { selected = active },
        shape = MaterialTheme.shapes.medium,
        color = if (passed || out) colors.surface else colors.surfaceContainer,
        border = when {
            active -> BorderStroke(4.dp, colors.primary)
            passed || out -> BorderStroke(1.dp, colors.outline)
            else -> null
        },
    ) {
        Column(verticalArrangement = Arrangement.SpaceBetween) {
            Row(
                Modifier.heightIn(min = touchTarget()).padding(horizontal = 16.dp, vertical = 8.dp),
                Arrangement.spacedBy(12.dp),
                Alignment.CenterVertically,
            ) {
                SeatGlyph(seat.color, Modifier.size(if (expanded) 40.dp else 28.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        seat.name,
                        color = if (passed || out) colors.onSurface.copy(alpha = 0.7f) else colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = if (expanded) type.displaySmall else type.titleLarge,
                    )
                    val state = if (out) "Eliminated" else "Passed".takeIf { passed }
                    val line = listOfNotNull(state, detail).joinToString(" · ")
                    if (line.isNotEmpty()) Text(line, maxLines = 1, style = type.bodyMedium)
                }
                trailing()
            }
            below?.invoke()
        }
    }
}
