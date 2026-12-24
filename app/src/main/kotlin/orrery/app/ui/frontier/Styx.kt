package orrery.app.ui.frontier

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import orrery.app.ui.design.ListRow
import orrery.app.ui.design.LocalReadOnly
import orrery.app.ui.design.MenuAct
import orrery.app.ui.design.Padded
import orrery.app.ui.design.RowMenu
import orrery.app.ui.design.SeatChips
import orrery.app.ui.design.SeatGlyph
import orrery.app.ui.design.Section
import orrery.game.frontier.giveStyx
import orrery.game.frontier.loseStyx
import orrery.game.frontier.styxHolder
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.setup.isEliminated
import orrery.game.setup.seat
import orrery.game.setup.seatsPlaying

/** Who holds Styx; a tap on another player hands it over, point and all. */
@Composable
internal fun Styx(state: GameState, onAct: (Command) -> Unit) {
    val holder = state.styxHolder()?.let(state::seat)
    Section("Styx") {
        if (holder == null) {
            ListRow("Nobody holds it", onClick = null)
        } else {
            ListRow(
                holder.name,
                onClick = null,
                support = "Eliminated".takeIf { state.isEliminated(holder.id) },
                leading = { SeatGlyph(holder.color) },
                trailing = { RowMenu("Styx", listOf(MenuAct("Lose point") { onAct { loseStyx(holder.id) } })) },
            )
        }
        if (!LocalReadOnly.current) {
            Padded {
                Text(
                    "A point for as long as it is held. Tap who takes it.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                SeatChips(
                    state.seatsPlaying().filter { it != holder },
                    onChoose = { seat -> onAct { giveStyx(seat.id, from = holder?.id) } },
                    description = { "Styx goes to ${it.name}" },
                )
            }
        }
    }
}
