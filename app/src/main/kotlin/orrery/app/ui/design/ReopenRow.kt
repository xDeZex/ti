package orrery.app.ui.design

import androidx.compose.runtime.Composable
import orrery.game.Seat
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.score.points
import orrery.game.score.reopenGame
import orrery.game.score.winnerStands

/** Takes the end back. Where the score no longer bears out the [winner], it says what they have now. */
@Composable
fun ReopenRow(state: GameState, winner: Seat, onAct: (Command) -> Unit) = ListRow(
    "Reopen game",
    { onAct { reopenGame() } },
    support = if (state.winnerStands()) {
        "${winner.name} has won"
    } else {
        "The score has changed: ${winner.name} has ${state.points(winner.id)}"
    },
    leading = { SeatGlyph(winner.color) },
)
