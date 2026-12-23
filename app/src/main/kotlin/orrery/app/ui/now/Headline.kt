package orrery.app.ui.now

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import orrery.app.ui.design.InitiativeRing
import orrery.app.ui.design.LocalExpanded
import orrery.game.SeatId
import orrery.game.log.GameState
import orrery.game.round.activeSeat
import orrery.game.round.initiativeOrder
import orrery.game.round.nextSeat
import orrery.game.setup.factionName
import orrery.game.setup.seat

/**
 * [title] to be read from across the table, a line above and below it, and the ring of seats beside it. The faction
 * of the [seat] the title names stands under it.
 */
@Composable
internal fun Headline(state: GameState, above: String, title: String, below: String? = null, seat: SeatId? = null) {
    val expanded = LocalExpanded.current
    val type = MaterialTheme.typography
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(above, style = if (expanded) type.displaySmall else type.titleLarge)
            Text(
                title,
                style = if (expanded) {
                    type.displayLarge.copy(fontSize = 72.sp, lineHeight = 76.sp)
                } else {
                    type.displayMedium
                },
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            seat?.let(state::factionName)?.let {
                Text(it, style = if (expanded) type.headlineMedium else type.titleMedium)
            }
            if (below != null) Text(below, style = if (expanded) type.headlineLarge else type.titleLarge)
        }
        InitiativeRing(
            order = state.initiativeOrder().mapNotNull(state::seat),
            active = state.activeSeat(),
            next = state.nextSeat(),
            passed = state.round.passed,
            modifier = Modifier.size(if (expanded) 200.dp else 128.dp),
        )
    }
}
