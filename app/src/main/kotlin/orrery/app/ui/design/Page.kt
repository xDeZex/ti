package orrery.app.ui.design

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** A column of rows grows no wider than this: past it a row's control or chevron is too far from its name. */
val ReadingWidth = 640.dp

/** A whole scrolling screen outside a game; it scrolls between the system bars. [top] stays above it: a [TopBar]. */
@Composable
fun Page(top: (@Composable () -> Unit)? = null, content: @Composable ColumnScope.(expanded: Boolean) -> Unit) = Window {
    Column(Modifier.safeDrawingPadding()) {
        top?.invoke()
        Box(Modifier.weight(1f)) { ScrollingPane(content = content) }
    }
}

/** The scrolling content of a screen inside a game's frame, under its [top] if it has one. */
@Composable
fun ScrollingPane(
    top: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.(expanded: Boolean) -> Unit,
) {
    val expanded = LocalExpanded.current
    Column(Modifier.fillMaxSize()) {
        top?.invoke()
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = sideMargin(), vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            content(expanded)
        }
    }
}
