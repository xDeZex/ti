package orrery.app.ui.now

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.LocalExpanded
import orrery.app.ui.design.SeatGlyph
import orrery.app.ui.design.StageTitle
import orrery.game.Seat

/** The seat with what it does for a name, so that a headline such as "Dan picks" keeps glyph and motion. */
internal fun Seat.doing(what: String) = copy(name = "$name $what")

/** A sentence about [seat] that is too long for the size of a name. */
@Composable
internal fun SeatTitle(seat: Seat, title: String, support: String?) =
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        val expanded = LocalExpanded.current
        SeatGlyph(seat.color, Modifier.padding(top = 8.dp).size(if (expanded) 40.dp else 28.dp))
        StageTitle(title, support, Modifier.weight(1f))
    }
