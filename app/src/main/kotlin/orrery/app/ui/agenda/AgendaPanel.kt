package orrery.app.ui.agenda

import androidx.compose.runtime.Composable
import orrery.app.ui.design.Placeholder
import orrery.game.event.GameEvent
import orrery.game.log.GameState

@Composable
fun AgendaPanel(state: GameState, onAct: (List<GameEvent>) -> Unit) =
    Placeholder("Agenda phase", "Votes and outcomes will be here.")
