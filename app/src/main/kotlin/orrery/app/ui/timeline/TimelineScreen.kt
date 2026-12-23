package orrery.app.ui.timeline

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import orrery.app.SessionState
import orrery.app.ui.design.ScrollingPane
import orrery.app.ui.design.Segments
import orrery.app.ui.design.grouped
import orrery.app.ui.design.sideMargin
import orrery.game.log.Command
import orrery.game.score.isOver

private enum class Tab(val label: String) { Acts("Acts"), Correct("Correct"), Summary("Summary") }

/**
 * [onUndo] takes a count, so that a rewind to any act is one record. A game that is over opens on its summary; a
 * read-only game has nothing to correct.
 */
@Composable
fun TimelineScreen(
    session: SessionState,
    onAct: (Command) -> Unit,
    onUndo: (steps: Int) -> Unit,
    onRedo: () -> Unit,
    onShare: (Bitmap) -> Unit,
) {
    val over = session.game.isOver()
    var chosen by rememberSaveable(over) { mutableStateOf(if (over) Tab.Summary else Tab.Acts) }
    val tabs = if (session.readOnly) listOf(Tab.Acts, Tab.Summary) else Tab.entries
    val tab = chosen.takeIf { it in tabs } ?: Tab.Acts
    Column(Modifier.fillMaxSize()) {
        // The bar of this screen: which of its views is on.
        Box(Modifier.fillMaxWidth().grouped().padding(horizontal = sideMargin(), vertical = 8.dp)) {
            Segments(tabs, tab, { it.label }, { chosen = it }, Modifier.widthIn(max = 640.dp).fillMaxWidth())
        }
        Box(Modifier.weight(1f)) {
            when (tab) {
                Tab.Acts -> ActList(session, onUndo)
                Tab.Correct -> ScrollingPane { Corrections(session.game, onAct) }
                Tab.Summary -> SummarySection(session, onShare)
            }
        }
    }
}
