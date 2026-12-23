package orrery.app.ui.frontier

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import orrery.game.log.GameState

/** The galactic events chosen for this game and what each does; nothing in a game without any. */
@Composable
internal fun GalacticEvents(state: GameState) {
    val events = state.setup.ruleset.galacticEventsInPlay()
    if (events.isEmpty()) return
    Text("Galactic events", style = MaterialTheme.typography.headlineMedium)
    Cells(events) { event, modifier ->
        Card(modifier) {
            Text(event.name, style = MaterialTheme.typography.titleLarge)
            Text(event.summary, style = MaterialTheme.typography.bodyLarge)
        }
    }
}
