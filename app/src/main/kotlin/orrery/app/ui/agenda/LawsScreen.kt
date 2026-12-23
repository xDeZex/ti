package orrery.app.ui.agenda

import androidx.compose.runtime.Composable
import orrery.app.ui.design.Placeholder
import orrery.game.event.GameEvent
import orrery.game.log.GameState

@Composable
fun LawsScreen(state: GameState, onAct: (List<GameEvent>) -> Unit) =
    Placeholder("Laws", "The laws in play will be here.")
