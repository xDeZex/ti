package orrery.app.ui.design

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

private val ExpandedWidth = 840.dp

/** Whether the window is wide enough for two panes; the width decides, never the kind of device. */
val LocalExpanded = compositionLocalOf { false }

/** The whole window. Everything below it can read [LocalExpanded]. */
@Composable
fun Window(content: @Composable () -> Unit) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        BoxWithConstraints {
            CompositionLocalProvider(LocalExpanded provides (maxWidth >= ExpandedWidth), content = content)
        }
    }
}
