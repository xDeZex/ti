package orrery.app.ui.players

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import orrery.game.Seat
import orrery.game.log.Command
import orrery.game.log.GameState

/** Everything kept for one seat. */
@Composable
internal fun SheetView(state: GameState, seat: Seat, onAct: (Command) -> Unit) {
    Text(seat.name, style = MaterialTheme.typography.headlineLarge)
    Counters(state, seat, onAct)
    Technologies(state, seat, onAct)
    PlanetList(state, seat, onAct)
    LeaderList(state, seat, onAct)
    RelicList(state, seat, onAct)
    NoteField(state, seat, onAct)
}
