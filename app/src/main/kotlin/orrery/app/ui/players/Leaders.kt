package orrery.app.ui.players

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import orrery.app.ui.design.MenuAct
import orrery.app.ui.design.Padded
import orrery.app.ui.design.RowMenu
import orrery.app.ui.design.Section
import orrery.app.ui.design.TextAction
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
    Section("Leaders") {
        leaders.forEach { Leader(seat, it, onAct) }
    }
}

/** The usual next step is a tap; the way back, which is rare, is in the leader's menu. */
@Composable
private fun Leader(seat: Seat, entry: SeatLeader, onAct: (Command) -> Unit) = Padded {
    val name = entry.leader.name
    fun take(to: LeaderStatus) = onAct { setLeader(seat.id, entry.leader.id, to) }
    val verb = entry.verb(entry.next)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.titleMedium)
            Text("${entry.kind.name} · ${entry.word()}", style = MaterialTheme.typography.bodyMedium)
        }
        TextAction(verb, { take(entry.next) }, Modifier.semantics { contentDescription = "$verb $name" })
        entry.back?.let { RowMenu(name, listOf(MenuAct(entry.verb(it)) { take(it) })) }
    }
    Text(entry.leader.summary, style = MaterialTheme.typography.bodyMedium)
    if (entry.status == LeaderStatus.Locked) {
        Text("To unlock: ${entry.leader.unlock}", style = MaterialTheme.typography.bodyMedium)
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
