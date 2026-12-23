package orrery.app.ui.table

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import orrery.app.SessionState
import orrery.app.ui.design.Problem
import orrery.app.ui.design.QuietButton
import orrery.app.ui.design.ScrollingPane
import orrery.app.ui.design.UndoBar
import orrery.app.ui.design.Window
import orrery.game.log.Command
import orrery.store.Clock
import orrery.store.Theme

/**
 * Fills the window: the table view has no navigation around it, so it shows the file's problem and the undo bar
 * itself. [clock] is for the time per seat, [theme] and [onTheme] for the switch against lamp glare.
 */
@Composable
fun TableScreen(
    session: SessionState,
    onAct: (Command) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    clock: Clock,
    theme: Theme,
    onTheme: (Theme) -> Unit,
    onBack: () -> Unit,
) = Window {
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        session.problem?.let { Problem(it, Modifier.fillMaxWidth().padding(16.dp)) }
        Box(Modifier.weight(1f)) {
            ScrollingPane {
                QuietButton("Back", onBack)
                Text("Table view", style = MaterialTheme.typography.displaySmall)
                Text("The seats around the table will be here.", style = MaterialTheme.typography.bodyLarge)
            }
        }
        UndoBar(session.undo, session.redo, onUndo, onRedo)
    }
}
