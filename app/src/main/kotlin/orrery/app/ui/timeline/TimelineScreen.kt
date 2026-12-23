package orrery.app.ui.timeline

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import orrery.app.SessionState
import orrery.app.ui.design.LocalExpanded
import orrery.app.ui.design.touchTarget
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
    Column(
        Modifier.fillMaxSize().padding(if (LocalExpanded.current) 32.dp else 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Timeline", style = MaterialTheme.typography.headlineLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            tabs.forEach {
                FilterChip(it == tab, { chosen = it }, { Text(it.label) }, Modifier.heightIn(min = touchTarget()))
            }
        }
        val page = Modifier.weight(1f).widthIn(max = 720.dp)
        when (tab) {
            Tab.Acts -> ActList(session, onUndo, Modifier.weight(1f))
            Tab.Correct -> Column(page.verticalScroll(rememberScrollState())) { Corrections(session.game, onAct) }
            Tab.Summary -> Column(page.verticalScroll(rememberScrollState())) { SummarySection(session, onShare) }
        }
    }
}
