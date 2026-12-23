package orrery.app.ui.timeline

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import orrery.game.Seat
import orrery.game.log.GameSummary

@Composable
internal fun Times(seats: List<Seat>, summary: GameSummary) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        seats.forEach { seat ->
            val time = duration(summary.seatTime[seat.id] ?: 0L)
            SeatLine(seat, time, "${seat.name} took $time")
        }
        summary.phaseTime.forEach { (phase, time) ->
            Text("${phase.name} phase: ${duration(time)}", style = MaterialTheme.typography.bodyLarge)
        }
        Text("Counted from tap to tap, breaks included.", style = MaterialTheme.typography.bodyMedium)
    }
}

private fun duration(millis: Long): String {
    val seconds = millis / 1_000
    return when {
        seconds >= 3_600 -> "${seconds / 3_600} h ${seconds % 3_600 / 60} min"
        seconds >= 60 -> "${seconds / 60} min ${seconds % 60} s"
        else -> "$seconds s"
    }
}
