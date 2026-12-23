package orrery.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.Destinations
import orrery.app.ui.design.LocalRail
import orrery.app.ui.design.Problem
import orrery.app.ui.design.UndoBar
import orrery.app.ui.design.Window

private val DESTINATIONS =
    listOf("Now" to Screen.Now, "Score" to Screen.Score, "Players" to Screen.Players, "Tools" to Screen.Tools)

/**
 * What stands around every screen of a game but the table view: the four destinations and the undo bar. What the
 * keyboard leaves of the height is for the field and what it finds.
 */
@OptIn(ExperimentalLayoutApi::class)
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
        val rail = LocalRail.current
        val typing = WindowInsets.isImeVisible
        Row(Modifier.fillMaxSize().safeDrawingPadding()) {
            if (rail) destinations()
            Column(Modifier.weight(1f)) {
                session.problem?.let { Problem(it, Modifier.fillMaxWidth().padding(16.dp)) }
                Box(Modifier.weight(1f)) { content() }
                if (!typing) UndoBar(session.undo, session.redo, onUndo, onRedo)
                if (!rail && !typing) destinations()
            }
        }
    }
}
