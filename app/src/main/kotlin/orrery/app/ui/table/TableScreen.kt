package orrery.app.ui.table

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import orrery.app.ui.design.Page
import orrery.app.ui.design.QuietButton
import orrery.game.event.GameEvent
import orrery.game.log.GameState

/** Fills the window: the table view has no navigation around it. */
@Composable
fun TableScreen(state: GameState, onAct: (List<GameEvent>) -> Unit, onBack: () -> Unit) = Page {
    QuietButton("Back", onBack)
    Text("Table view", style = MaterialTheme.typography.displaySmall)
    Text("The seats around the table will be here.", style = MaterialTheme.typography.bodyLarge)
}
