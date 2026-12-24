package orrery.app.ui.design

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * What the screen is for, and beside it on a tablet what the table looks up meanwhile. The [side] scrolls by itself and
 * has its margins from here; [main] brings its own, as an [ActionPane] does. [main] stays where it is in the
 * composition when the window changes, so that a tablet that is turned keeps what was open and typed.
 */
@Composable
fun TwoPanes(side: @Composable () -> Unit, main: @Composable () -> Unit) {
    Row(Modifier.fillMaxSize()) {
        Box(Modifier.weight(3f).fillMaxHeight(), propagateMinConstraints = true) { main() }
        if (LocalExpanded.current) SideColumn(side)
    }
}

@Composable
private fun RowScope.SideColumn(side: @Composable () -> Unit) = Column(
    Modifier
        .weight(2f)
        .fillMaxHeight()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 24.dp, vertical = 16.dp),
    Arrangement.spacedBy(24.dp),
) { side() }
