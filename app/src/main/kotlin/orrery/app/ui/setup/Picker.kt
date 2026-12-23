package orrery.app.ui.setup

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.IconAction
import orrery.app.ui.design.OrreryIcons
import orrery.app.ui.design.Page
import orrery.app.ui.design.ScrollingPane
import orrery.app.ui.design.StageTitle
import orrery.app.ui.design.TopBar
import orrery.app.ui.design.grouped

/**
 * A choice that takes the whole screen. Outside a game it has a top bar; [inGame] the frame has one already, so it has
 * a title with a cross.
 */
@Composable
internal fun Picker(title: String, onBack: () -> Unit, inGame: Boolean, content: @Composable ColumnScope.() -> Unit) {
    BackHandler(onBack = onBack)
    if (inGame) {
        ScrollingPane {
            Row(Modifier.fillMaxWidth().grouped(), verticalAlignment = Alignment.CenterVertically) {
                StageTitle(title, modifier = Modifier.weight(1f))
                IconAction(OrreryIcons.Close, "Close", onBack)
            }
            Narrow(content)
        }
    } else {
        Page(top = { TopBar(title, onBack) }) { Narrow(content) }
    }
}

/** No wider than a line that is read at one glance. */
@Composable
private fun Narrow(content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.widthIn(max = 640.dp), Arrangement.spacedBy(24.dp), content = content)

/** At the end of a row that is chosen. */
@Composable
internal fun Tick() = Icon(OrreryIcons.Tick, contentDescription = null, Modifier.size(20.dp))
