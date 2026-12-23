package orrery.app.ui.now

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.QuietButton
import orrery.app.ui.design.SeatGlyph
import orrery.game.Seat
import orrery.game.SeatId
import orrery.game.log.GameState
import orrery.game.round.cardsOf
import orrery.game.round.seatsInOrder
import orrery.game.round.zeroToken
import orrery.game.setup.isEliminated

/**
 * Every seat in turn order with what decides it: its strategy cards, and which of them are used. The eliminated ones
 * come last.
 */
@Composable
internal fun SeatOrder(state: GameState) = state.seatsInOrder().forEach { seat ->
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        SeatGlyph(seat.color, Modifier.size(28.dp))
        Column {
            Text(seat.name, style = MaterialTheme.typography.titleLarge)
            val holds = holdings(state, seat.id)
            if (holds.isNotEmpty()) Text(holds, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

private fun holdings(state: GameState, seat: SeatId): String = buildList {
    if (state.isEliminated(seat)) return "eliminated"
    if (seat == state.zeroToken()) add("0 token")
    state.cardsOf(seat).forEach { card ->
        add("${card.initiative} ${card.name}" + if (card.id in state.round.played) " (used)" else "")
    }
    if (seat in state.round.passed) add("passed")
}.joinToString(" · ")

/** One tap on the seat that is meant. */
@Composable
internal fun SeatChoice(seats: List<Seat>, onChoose: (SeatId) -> Unit) = FlowRow(
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
) {
    seats.forEach { seat -> QuietButton(seat.name, { onChoose(seat.id) }) }
}
