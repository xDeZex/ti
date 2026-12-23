package orrery.app.ui.design

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** Always in sight: undo replaces every "are you sure". [undo] and [redo] name the act, null when there is none. */
@Composable
fun UndoBar(undo: String?, redo: String?, onUndo: () -> Unit, onRedo: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(horizontal = 8.dp), Arrangement.SpaceBetween) {
        Step("Undo", undo, onUndo, Modifier.weight(1f, fill = false))
        Step("Redo", redo, onRedo, Modifier.weight(1f, fill = false))
    }
}

@Composable
private fun Step(verb: String, act: String?, onClick: () -> Unit, modifier: Modifier) {
    TextButton(
        onClick,
        modifier.heightIn(min = 56.dp),
        enabled = act != null,
        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
    ) {
        Text(
            if (act == null) verb else "$verb: $act",
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.titleMedium,
        )
    }
}
