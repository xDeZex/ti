package orrery.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.Destinations
import orrery.app.ui.design.LocalExpanded
import orrery.app.ui.design.UndoBar
import orrery.app.ui.design.Window

private val DESTINATIONS =
    listOf("Now" to Screen.Now, "Score" to Screen.Score, "Players" to Screen.Players, "Tools" to Screen.Tools)

/** What stands around every screen of a game but the table view: the four destinations and the undo bar. */
@Composable
fun GameFrame(
    session: SessionState,
    screen: Screen.InGame,
    onSwitch: (Screen.InGame) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    content: @Composable () -> Unit,
) {
    // A tool opened from Tools still belongs to it.
    val selected = DESTINATIONS.indexOfFirst { it.second == screen }.takeIf { it >= 0 } ?: DESTINATIONS.lastIndex
    val destinations = @Composable {
        Destinations(DESTINATIONS.map { it.first }, selected) { onSwitch(DESTINATIONS[it].second) }
    }
    Window {
        val expanded = LocalExpanded.current
        Row(Modifier.fillMaxSize().safeDrawingPadding()) {
            if (expanded) destinations()
            Column(Modifier.weight(1f)) {
                session.problem?.let {
                    Text(
                        it,
                        Modifier.fillMaxWidth().padding(16.dp),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
                Box(Modifier.weight(1f)) { content() }
                UndoBar(session.undo, session.redo, onUndo, onRedo)
                if (!expanded) destinations()
            }
        }
    }
}
