package orrery.app.ui.players

import androidx.compose.runtime.Composable
import orrery.app.ui.design.Placeholder
import orrery.game.event.GameEvent
import orrery.game.log.GameState

@Composable
fun PlayersScreen(state: GameState, onAct: (List<GameEvent>) -> Unit) =
    Placeholder("Players", "Counters, technologies and planets per player will be here.")
