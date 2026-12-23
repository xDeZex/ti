package orrery.app.ui.agenda

import androidx.compose.runtime.Composable
import orrery.app.ui.design.Placeholder
import orrery.game.log.Command
import orrery.game.log.GameState

@Composable
fun LawsScreen(state: GameState, onAct: (Command) -> Unit) = Placeholder("Laws", "The laws in play will be here.")
