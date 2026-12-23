package orrery.app.ui.players

import androidx.compose.runtime.Composable
import orrery.app.ui.design.Placeholder
import orrery.game.log.Command
import orrery.game.log.GameState

@Composable
fun PlayersScreen(state: GameState, onAct: (Command) -> Unit) =
    Placeholder("Players", "Counters, technologies and planets per player will be here.")
