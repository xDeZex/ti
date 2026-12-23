package orrery.app.ui.frontier

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import orrery.app.ui.design.ListRow
import orrery.app.ui.design.LocalReadOnly
import orrery.app.ui.design.MenuAct
import orrery.app.ui.design.RowMenu
import orrery.app.ui.design.SeatGlyph
import orrery.app.ui.design.Section
import orrery.game.frontier.breakthrough
import orrery.game.frontier.hasBreakthrough
import orrery.game.frontier.setBreakthrough
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.setup.isEliminated

/**
 * Who has their breakthrough. A first slice brings it by itself; a tap on a row without one and the menu of a row with
 * one are for the other ways and mistakes.
 */
@Composable
internal fun Breakthroughs(state: GameState, onAct: (Command) -> Unit) {
    Section("Breakthroughs") {
        state.setup.seats.forEach { seat ->
            val owned = state.hasBreakthrough(seat.id)
            val card = state.breakthrough(seat.id)
            val out = state.isEliminated(seat.id)
            val name = card?.name ?: "Breakthrough"
            val has = if (owned) "$name ✓" else "$name, not gained yet"
            val status = listOfNotNull("Eliminated".takeIf { out }, has).joinToString(" · ")
            val gains = !owned && !out && !LocalReadOnly.current
            val gain: (() -> Unit)? = if (gains) ({ onAct { setBreakthrough(seat.id, true) } }) else null
            ListRow(
                seat.name,
                onClick = gain,
                modifier = if (gains) {
                    Modifier.semantics { contentDescription = "Gain ${seat.name}'s breakthrough" }
                } else {
                    Modifier
                },
                support = if (owned && card != null) "$status\n${card.summary}" else status,
                leading = { SeatGlyph(seat.color) },
                trailing = when {
                    gains -> (
                        { Text("Gain", style = MaterialTheme.typography.titleMedium) }
                        )

                    owned -> (
                        {
                            val remove = MenuAct("Remove") { onAct { setBreakthrough(seat.id, false) } }
                            RowMenu("${seat.name}'s breakthrough", listOf(remove))
                        }
                        )

                    else -> null
                },
            )
        }
    }
}
