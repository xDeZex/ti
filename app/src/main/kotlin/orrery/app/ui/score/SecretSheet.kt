package orrery.app.ui.score

import androidx.compose.runtime.Composable
import orrery.app.ui.design.ListRow
import orrery.app.ui.design.LocalReadOnly
import orrery.app.ui.design.MenuAct
import orrery.app.ui.design.RowMenu
import orrery.app.ui.design.SeatGlyph
import orrery.app.ui.design.Section
import orrery.app.ui.design.Sheet
import orrery.game.Seat
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.score.scoredSecrets
import orrery.game.score.secretsToScore
import orrery.game.score.toggleScore
import orrery.game.setup.isEliminated

/**
 * One seat's secrets: those it has scored, to take back, and those it can still score, where a pick scores and closes.
 * Closing also brings into sight whatever advice says against the pick.
 */
@Composable
internal fun SecretSheet(state: GameState, seat: Seat, onAct: (Command) -> Unit, onClose: () -> Unit) {
    val scored = state.scoredSecrets(seat.id)
    Sheet("${seat.name}'s secrets", onClose, glyph = { SeatGlyph(seat.color) }) {
        if (scored.isNotEmpty()) {
            Section(null) {
                scored.forEach { card ->
                    ListRow(
                        "Scored: ${card.name}",
                        onClick = null,
                        support = card.condition,
                        trailing = {
                            val takeBack =
                                MenuAct("Take back") { onAct { toggleScore(seat.id, card.id, scored = true) } }
                            RowMenu(card.name, listOf(takeBack))
                        },
                    )
                }
            }
        }
        if (!state.isEliminated(seat.id) && !LocalReadOnly.current) {
            CardRows("Search secrets", state.secretsToScore(seat.id), { it.name }) { card ->
                onAct { toggleScore(seat.id, card.id, scored = false) }
                onClose()
            }
        }
    }
}
