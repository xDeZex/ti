package orrery.app.ui.frontier

import androidx.compose.runtime.Composable
import orrery.app.ui.design.ListRow
import orrery.app.ui.design.Section
import orrery.game.log.GameState

/** The galactic events chosen for this game and what each does; nothing in a game without any. */
@Composable
internal fun GalacticEvents(state: GameState) {
    val events = state.setup.ruleset.galacticEventsInPlay()
    if (events.isEmpty()) return
    Section("Galactic events") {
        events.forEach { ListRow(it.name, onClick = null, support = it.summary) }
    }
}
