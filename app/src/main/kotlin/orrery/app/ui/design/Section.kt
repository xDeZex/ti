package orrery.app.ui.design

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * A titled group: everything that can be tapped stands in one, in the dock or in a bar. Rows fill it edge to edge;
 * anything else goes in a [Padded]. [action] is a small act on the whole group, at the title's right end.
 */
@Composable
fun Section(
    title: String?,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val group = remember { Group() }
    Column(modifier.fillMaxWidth().grouped(), Arrangement.spacedBy(8.dp)) {
        if (title != null || action != null) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (title == null) {
                    Spacer(Modifier.weight(1f))
                } else {
                    Text(
                        title,
                        Modifier.weight(1f).semantics { heading() },
                        style = MaterialTheme.typography.titleLarge,
                    )
                }
                action?.invoke()
            }
        }
        CompositionLocalProvider(LocalGroup provides group) {
            Column(Modifier.fillMaxWidth().groupGround(group), group.arrangement, content = content)
        }
    }
}

/** A child of a [Section] that is not a row: it stands on the group's ground, in from its edges. */
@Composable
fun Padded(content: @Composable ColumnScope.() -> Unit) = CompositionLocalProvider(LocalGroup provides null) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        Arrangement.spacedBy(8.dp),
        content = content,
    )
}
