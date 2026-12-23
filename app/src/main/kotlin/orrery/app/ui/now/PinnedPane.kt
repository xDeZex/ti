package orrery.app.ui.now

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.LocalExpanded
import orrery.app.ui.design.ScrollingPane

/** [content] scrolls; what is tapped every turn stays in reach below it. */
@Composable
internal fun PinnedPane(
    buttons: @Composable ColumnScope.() -> Unit,
    content: @Composable ColumnScope.(expanded: Boolean) -> Unit,
) = Column {
    Box(Modifier.weight(1f)) { ScrollingPane(content = content) }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = if (LocalExpanded.current) 32.dp else 16.dp, vertical = 8.dp),
        Arrangement.spacedBy(8.dp),
        content = buttons,
    )
}
