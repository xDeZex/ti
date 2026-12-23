package orrery.app.ui.timeline

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import orrery.game.Seat
import orrery.game.log.GameSummary
import orrery.game.log.TimerStats

@Composable
internal fun Times(seats: List<Seat>, summary: GameSummary) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        seats.forEach { seat ->
            val time = duration(summary.seatTime[seat.id] ?: 0L)
            SeatLine(seat, time, "${seat.name} took $time")
            summary.timer?.get(seat.id)?.let { TimerLines(it) }
        }
        summary.phaseTime.forEach { (phase, time) ->
            Text("${phase.name} phase: ${duration(time)}", style = MaterialTheme.typography.bodyLarge)
        }
        Text("Pauses are not counted.", style = MaterialTheme.typography.bodyMedium)
    }
}

/** What the turn timer saw of the seat above, only what there is to tell. */
@Composable
private fun TimerLines(stats: TimerStats) {
    val turns = if (stats.turns == 1) "1 turn" else "${stats.turns} turns"
    val beyond = listOfNotNull(
        "${duration(stats.fromBank)} from the bank".takeIf { stats.fromBank > 0 },
        "${duration(stats.over)} over".takeIf { stats.over > 0 },
    )
    val lines = listOfNotNull(
        "$turns, ${duration(stats.averageTurn)} on average, longest ${duration(stats.longestTurn)}"
            .takeIf { stats.turns > 0 },
        beyond.joinToString().takeIf { beyond.isNotEmpty() },
    )
    lines.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
}

private fun duration(millis: Long): String {
    val seconds = millis / 1_000
    return when {
        seconds >= 3_600 -> "${seconds / 3_600} h ${seconds % 3_600 / 60} min"
        seconds >= 60 -> "${seconds / 60} min ${seconds % 60} s"
        else -> "$seconds s"
    }
}
