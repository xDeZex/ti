package orrery.app.ui.timeline

import androidx.compose.runtime.Composable
import orrery.app.SessionState
import orrery.app.ui.design.Placeholder
import orrery.game.log.Command

/** [onUndo] takes a count, so that a rewind to any act is one record. */
@Composable
fun TimelineScreen(session: SessionState, onAct: (Command) -> Unit, onUndo: (steps: Int) -> Unit, onRedo: () -> Unit) =
    Placeholder("Timeline", "Every act of the game will be here.")
