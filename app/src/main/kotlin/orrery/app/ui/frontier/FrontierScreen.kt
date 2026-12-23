package orrery.app.ui.frontier

import androidx.compose.runtime.Composable
import orrery.app.ui.design.Placeholder
import orrery.game.event.GameEvent
import orrery.game.log.GameState

@Composable
fun FrontierScreen(state: GameState, onAct: (List<GameEvent>) -> Unit) =
    Placeholder("Expedition", "The expedition and the Fracture will be here.")
