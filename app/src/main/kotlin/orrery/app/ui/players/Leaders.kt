package orrery.app.ui.players

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.QuietButton
import orrery.game.Seat
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.sheet.LeaderKind
import orrery.game.sheet.LeaderStatus
import orrery.game.sheet.SeatLeader
import orrery.game.sheet.leadersOf
import orrery.game.sheet.setLeader

@Composable
internal fun LeaderList(state: GameState, seat: Seat, onAct: (Command) -> Unit) {
    val leaders = state.leadersOf(seat.id)
    if (leaders.isEmpty()) return
    Text("Leaders", style = MaterialTheme.typography.titleLarge)
    leaders.forEach { entry ->
        val name = entry.leader.name
        Text("$name · ${entry.kind.name} · ${entry.word()}", style = MaterialTheme.typography.titleMedium)
        Text(entry.leader.summary, style = MaterialTheme.typography.bodyMedium)
        if (entry.status == LeaderStatus.Locked) {
            Text("To unlock: ${entry.leader.unlock}", style = MaterialTheme.typography.bodyMedium)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOfNotNull(entry.next, entry.back).forEach { to ->
                val verb = entry.verb(to)
                QuietButton(
                    verb,
                    { onAct { setLeader(seat.id, entry.leader.id, to) } },
                    Modifier.semantics { contentDescription = "$verb $name" },
                )
            }
        }
    }
}

private fun SeatLeader.word(): String =
    if (status == LeaderStatus.Ready && kind != LeaderKind.Agent) "Unlocked" else status.name

/** What the button that leads to [to] is called. */
private fun SeatLeader.verb(to: LeaderStatus): String = when (to) {
    LeaderStatus.Locked -> "Lock"

    LeaderStatus.Exhausted -> "Exhaust"

    LeaderStatus.Purged -> "Purge"

    LeaderStatus.Ready -> when (status) {
        LeaderStatus.Locked -> "Unlock"
        LeaderStatus.Purged -> "Bring back"
        LeaderStatus.Ready, LeaderStatus.Exhausted -> "Ready"
    }
}
