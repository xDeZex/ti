package orrery.app.ui.agenda

import androidx.compose.runtime.Composable
import orrery.app.ui.design.Placeholder
import orrery.game.log.Command
import orrery.game.log.GameState

@Composable
fun AgendaPanel(state: GameState, onAct: (Command) -> Unit) =
    Placeholder("Agenda phase", "Votes and outcomes will be here.")
