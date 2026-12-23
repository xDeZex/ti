package orrery.app.ui.timeline

import androidx.compose.runtime.Composable
import orrery.app.ui.design.Placeholder
import orrery.game.event.GameEvent
import orrery.game.log.GameLog
import orrery.game.log.GameState

@Composable
fun TimelineScreen(log: GameLog, state: GameState, onAct: (List<GameEvent>) -> Unit) =
    Placeholder("Timeline", "Every act of the game will be here.")
