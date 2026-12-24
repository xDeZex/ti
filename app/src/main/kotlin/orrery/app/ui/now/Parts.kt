package orrery.app.ui.now

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.LocalExpanded
import orrery.app.ui.design.LocalLow
import orrery.app.ui.design.SeatGlyph
import orrery.app.ui.design.StageTitle
import orrery.game.Seat

/** The seat with what it does for a name, so that a headline such as "Dan picks" keeps glyph and motion. */
internal fun Seat.doing(what: String) = copy(name = "$name $what")

/** Text above this takes the height that a list below it needs. */
private const val LARGE_TEXT = 1.3f

/** Whether what only informs has to make way for what there is to tap. */
@Composable
internal fun shortOfHeight() = LocalLow.current || LocalDensity.current.fontScale > LARGE_TEXT

/** A sentence about [seat] that is too long for the size of a name. */
@Composable
internal fun SeatTitle(seat: Seat, title: String, support: String?) =
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        val expanded = LocalExpanded.current
        val low = LocalLow.current
        SeatGlyph(seat.color, Modifier.padding(top = if (low) 0.dp else 8.dp).size(if (expanded) 40.dp else 28.dp))
        if (low) {
            Text(
                title,
                Modifier.weight(1f).semantics {
                    heading()
                    liveRegion = LiveRegionMode.Polite
                },
                style = MaterialTheme.typography.titleLarge,
            )
        } else {
            StageTitle(title, support, Modifier.weight(1f))
        }
    }
