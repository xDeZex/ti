package orrery.app.ui.design

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** Below this the two stand under each other, or neither could be read. */
private val NarrowWidth = 280.dp

/** Always in sight: undo replaces every "are you sure". [undo] and [redo] name the act, null when there is none. */
@Composable
fun UndoBar(undo: String?, redo: String?, onUndo: () -> Unit, onRedo: () -> Unit, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.fillMaxWidth().grouped().padding(horizontal = sideMargin() - 8.dp)) {
        if (maxWidth < NarrowWidth) {
            Column {
                Step("Undo", OrreryIcons.Undo, undo, onUndo, Modifier)
                Step("Redo", OrreryIcons.Redo, redo, onRedo, Modifier)
            }
        } else {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                // One that names no act is short; the other then has the rest of the width.
                fun share(act: String?) = if (act == null) Modifier else Modifier.weight(1f, fill = false)
                Step("Undo", OrreryIcons.Undo, undo, onUndo, share(undo))
                Step("Redo", OrreryIcons.Redo, redo, onRedo, share(redo))
            }
        }
    }
}

@Composable
private fun Step(verb: String, icon: ImageVector, act: String?, onClick: () -> Unit, modifier: Modifier) {
    TextButton(
        onClick,
        modifier.tappable(),
        enabled = act != null,
        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
        contentPadding = PaddingValues(horizontal = 8.dp),
    ) {
        Icon(icon, contentDescription = null, Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(
            if (act == null) verb else "$verb: $act",
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.titleMedium,
        )
    }
}
