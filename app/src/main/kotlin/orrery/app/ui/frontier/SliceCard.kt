package orrery.app.ui.frontier

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.QuietButton
import orrery.game.Seat
import orrery.game.SeatId
import orrery.game.frontier.SliceOnBoard

/**
 * One slice: its cost, who has it, and while [asking] a button for each of [seats], those that could have it.
 * [claimantOut] says its claimant is eliminated.
 */
@Composable
internal fun SliceCard(
    shown: SliceOnBoard,
    seats: List<Seat>,
    claimantOut: Boolean,
    asking: Boolean,
    onAsk: () -> Unit,
    onClaim: (SeatId) -> Unit,
    modifier: Modifier = Modifier,
) {
    val type = MaterialTheme.typography
    val (slice, claimant) = shown
    Card(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(slice.name, style = type.titleLarge)
                Text(slice.cost, style = type.bodyMedium)
                if (claimant != null) SeatName(claimant, claimantOut, Modifier.padding(top = 8.dp))
            }
            val verb = if (claimant == null) "Claim" else "Change"
            QuietButton(
                if (asking) "Cancel" else verb,
                onAsk,
                Modifier.semantics {
                    contentDescription = if (asking) "Cancel ${slice.name}" else "$verb ${slice.name}"
                },
            )
        }
        if (asking) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                seats.filter { it != claimant }.forEach { seat ->
                    SeatChoice(seat, "${seat.name} claims ${slice.name}") { onClaim(seat.id) }
                }
            }
        }
    }
}
