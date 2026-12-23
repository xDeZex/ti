package orrery.app.ui.tools

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.Chevron
import orrery.app.ui.design.ListRow
import orrery.app.ui.design.ScrollingPane
import orrery.app.ui.design.Section

/** [support] says what is behind the row, or how things stand there. */
data class Tool(val icon: ImageVector, val name: String, val support: String, val open: () -> Unit)

/** Tools that belong together; [title] is null where the rows speak for themselves. */
data class ToolGroup(val title: String?, val tools: List<Tool>)

/** Wider than this, a row's chevron is too far from its name. */
private val ColumnWidth = 640.dp

/** Everything that is looked up or rarely done. */
@Composable
fun ToolsScreen(groups: List<ToolGroup>) = ScrollingPane {
    groups.forEach { group ->
        Section(group.title, Modifier.widthIn(max = ColumnWidth)) {
            group.tools.forEach { tool ->
                ListRow(
                    tool.name,
                    tool.open,
                    support = tool.support,
                    leading = { Icon(tool.icon, contentDescription = null, Modifier.size(24.dp)) },
                    trailing = { Chevron() },
                )
            }
        }
    }
}
