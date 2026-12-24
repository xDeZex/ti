package orrery.app.ui.players

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.LifecycleStartEffect
import orrery.app.ui.design.LocalReadOnly
import orrery.app.ui.design.Padded
import orrery.app.ui.design.Section
import orrery.app.ui.design.TextAction
import orrery.app.ui.design.fieldColors
import orrery.game.Seat
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.sheet.setNote
import orrery.game.sheet.sheet

/**
 * One note is one act: typing stays in the field until it is saved, by the button or on the way out, be that another
 * screen, another seat or another app. Where nothing can be saved, as when the host is lost, it waits in sight.
 */
@Composable
internal fun NoteField(state: GameState, seat: Seat, onAct: (Command) -> Unit) {
    val saved = state.sheet(seat.id).note
    val readOnly = LocalReadOnly.current
    var draft by rememberSaveable(seat.id.index) { mutableStateOf(saved) }
    // The note the draft started from, and what was last sent to be saved.
    var from by rememberSaveable(seat.id.index) { mutableStateOf(saved) }
    var sent by rememberSaveable(seat.id.index) { mutableStateOf<String?>(null) }
    // The note has changed: by this field, by undo or redo, or on another device.
    if (saved != from) {
        draft = when {
            // Nothing typed: the field follows.
            draft == from -> saved

            // This field's own save, with whatever was typed since, or a note cleared under the typing.
            saved == sent || draft == saved || saved.isBlank() -> draft

            // Both are kept, in sight, for the player to sort out.
            else -> "$saved\n$draft"
        }
        from = saved
        sent = null
    }
    val save by rememberUpdatedState {
        // Only what was typed: a field left as it was must not take back a note changed meanwhile.
        if (!readOnly && draft != saved) {
            val text = draft
            val start = from
            sent = text
            onAct { setNote(seat.id, text, start) }
        }
    }
    LifecycleStartEffect(seat.id) { onStopOrDispose { save() } }
    // A field is for typing; where nothing can be kept, the note is only read.
    if (readOnly) {
        val lines = listOfNotNull(
            saved.takeIf { it.isNotBlank() },
            "Not saved: $draft".takeIf { draft != saved },
        )
        if (lines.isNotEmpty()) Section("Note") { lines.forEach { Line(it) } }
        return
    }
    Section("Note") {
        Padded {
            OutlinedTextField(
                draft,
                { draft = it },
                Modifier.fillMaxWidth(),
                label = { Text("Anything to remember") },
                colors = fieldColors(),
            )
            if (draft != saved) TextAction("Save note", save, Modifier.align(Alignment.End))
        }
    }
}
