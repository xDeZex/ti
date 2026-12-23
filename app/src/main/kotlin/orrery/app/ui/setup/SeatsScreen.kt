package orrery.app.ui.setup

import androidx.compose.runtime.Composable
import orrery.app.ui.design.Placeholder
import orrery.game.log.Command
import orrery.game.log.GameState

/** Changes to who sits where while the game is on. */
@Composable
fun SeatsScreen(state: GameState, onAct: (Command) -> Unit) =
    Placeholder("Seats", "Names, colours and factions will be changed here.")
