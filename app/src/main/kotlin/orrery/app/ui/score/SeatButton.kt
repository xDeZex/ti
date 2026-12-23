package orrery.app.ui.score

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.SeatGlyph
import orrery.app.ui.design.touchTarget
import orrery.game.Seat

/**
 * A button that stands for a seat: its glyph, [name], cut when long, and [points] when the button shows them. An
 * eliminated seat is [out] and says so under its name.
 */
@Composable
internal fun SeatButton(
    seat: Seat,
    name: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    points: Int? = null,
    out: Boolean = false,
) {
    OutlinedButton(
        onClick,
        modifier.heightIn(min = touchTarget()),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
    ) {
        SeatGlyph(seat.color, Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Column {
            Text(
                name,
                Modifier.widthIn(max = 80.dp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleMedium,
            )
            if (out) Text("Eliminated", style = MaterialTheme.typography.bodyMedium)
        }
        if (points != null) Text(" $points", style = MaterialTheme.typography.titleMedium)
    }
}
