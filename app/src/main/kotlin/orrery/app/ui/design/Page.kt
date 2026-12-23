package orrery.app.ui.design

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** A whole scrolling screen outside a game; it scrolls between the system bars, not under them. */
@Composable
fun Page(content: @Composable ColumnScope.(expanded: Boolean) -> Unit) = Window {
    Box(Modifier.safeDrawingPadding()) { ScrollingPane(content) }
}

/** The scrolling content of a screen inside a game's frame. */
@Composable
fun ScrollingPane(content: @Composable ColumnScope.(expanded: Boolean) -> Unit) {
    val expanded = LocalExpanded.current
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(if (expanded) 32.dp else 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        content(expanded)
    }
}

/** Says what will be here, until the package that owns the screen has built it. */
@Composable
fun Placeholder(title: String, text: String) = ScrollingPane {
    Text(title, style = MaterialTheme.typography.headlineLarge)
    Text(text, style = MaterialTheme.typography.bodyLarge)
}
