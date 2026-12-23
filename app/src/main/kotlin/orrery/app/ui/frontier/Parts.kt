package orrery.app.ui.frontier

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.LocalExpanded
import orrery.app.ui.design.SeatGlyph
import orrery.app.ui.design.touchTarget
import orrery.game.Seat

@Composable
internal fun Card(
    modifier: Modifier = Modifier,
    border: BorderStroke? = null,
    content: @Composable ColumnScope.() -> Unit,
) = Surface(
    modifier,
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.surfaceContainer,
    border = border,
) {
    Column(Modifier.padding(16.dp), Arrangement.spacedBy(8.dp), content = content)
}

/** The [items] under each other, two beside each other in a wide window. [cell] puts its modifier on what it draws. */
@Composable
internal fun <T> Cells(items: List<T>, cell: @Composable (T, Modifier) -> Unit) {
    val columns = if (LocalExpanded.current) 2 else 1
    items.chunked(columns).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            row.forEach { cell(it, Modifier.weight(1f)) }
            // An odd last one keeps the width of the others.
            if (row.size < columns) Spacer(Modifier.weight(1f))
        }
    }
}

/** An eliminated seat is [out] and says so under its name. */
@Composable
internal fun SeatName(seat: Seat, out: Boolean, modifier: Modifier = Modifier) =
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        SeatGlyph(seat.color)
        Spacer(Modifier.width(8.dp))
        Column {
            val type = MaterialTheme.typography
            Text(seat.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = type.headlineSmall)
            if (out) Text("Eliminated", style = type.bodyMedium)
        }
    }

@Composable
internal fun SeatChoice(seat: Seat, description: String, onClick: () -> Unit) {
    OutlinedButton(
        onClick,
        Modifier.heightIn(min = touchTarget()).semantics { contentDescription = description },
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
    ) {
        SeatGlyph(seat.color, Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(seat.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
    }
}
