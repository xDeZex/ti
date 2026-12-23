package orrery.app.ui.players

import androidx.compose.runtime.Composable
import orrery.game.Seat
import orrery.game.log.Command
import orrery.game.log.GameState

/** Everything kept for one seat. Whose it is stands above. */
@Composable
internal fun SheetView(state: GameState, seat: Seat, onAct: (Command) -> Unit) {
    Counters(state, seat, onAct)
    Technologies(state, seat, onAct)
    PlanetList(state, seat, onAct)
    LeaderList(state, seat, onAct)
    RelicList(state, seat, onAct)
    NoteField(state, seat, onAct)
}
