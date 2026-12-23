package orrery.app.ui.tools

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import orrery.app.ui.design.QuietButton
import orrery.app.ui.design.ScrollingPane

data class Tool(val name: String, val open: () -> Unit)

@Composable
fun ToolsScreen(tools: List<Tool>) = ScrollingPane {
    tools.forEach { QuietButton(it.name, it.open, Modifier.fillMaxWidth()) }
}
