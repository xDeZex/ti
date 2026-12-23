package orrery.app.ui.players

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import orrery.app.ui.design.ListRow
import orrery.app.ui.design.MenuAct
import orrery.app.ui.design.RowMenu
import orrery.app.ui.design.Section
import orrery.app.ui.design.unlessReadOnly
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

/** The usual next step is a tap on the row; the way back, which is rare, is in its menu, and so is a purge. */
@Composable
private fun Leader(seat: Seat, entry: SeatLeader, onAct: (Command) -> Unit) {
    val name = entry.leader.name
    fun take(to: LeaderStatus) = onAct { setLeader(seat.id, entry.leader.id, to) }
    val verb = entry.verb(entry.next)
    val purges = entry.next == LeaderStatus.Purged
    val inMenu = listOfNotNull(entry.next.takeIf { purges }, entry.back)
    val tap = unlessReadOnly { take(entry.next) }?.takeUnless { purges }
    ListRow(
        name,
        tap,
        if (tap == null) Modifier else Modifier.semantics { contentDescription = "$verb $name" },
        support = listOfNotNull(
            "${entry.kind.name} · ${entry.word()}",
            entry.leader.summary,
            "To unlock: ${entry.leader.unlock}".takeIf { entry.status == LeaderStatus.Locked },
        ).joinToString("\n"),
        trailing = {
            if (tap != null) Text(verb, style = MaterialTheme.typography.titleMedium)
            if (inMenu.isNotEmpty()) RowMenu(name, inMenu.map { to -> MenuAct(entry.verb(to)) { take(to) } })
        },
    )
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
