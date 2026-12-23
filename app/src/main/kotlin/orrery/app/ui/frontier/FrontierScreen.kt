package orrery.app.ui.frontier

import androidx.compose.runtime.Composable
import orrery.app.ui.design.Placeholder
import orrery.game.log.Command
import orrery.game.log.GameState

@Composable
fun FrontierScreen(state: GameState, onAct: (Command) -> Unit) =
    Placeholder("Expedition", "The expedition and the Fracture will be here.")
