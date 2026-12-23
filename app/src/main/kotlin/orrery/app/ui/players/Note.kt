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
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.LifecycleStartEffect
import orrery.app.ui.design.QuietButton
import orrery.game.Seat
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.sheet.setNote
import orrery.game.sheet.sheet

/**
 * One note is one act: typing stays in the field until it is saved, by the button or on the way out, be that another
 * screen, another seat or another app.
 */
@Composable
internal fun NoteField(state: GameState, seat: Seat, onAct: (Command) -> Unit) {
    val saved = state.sheet(seat.id).note
    // Keyed on the saved note: undo and redo replace what is in the field.
    var draft by rememberSaveable(seat.id.index, saved) { mutableStateOf(saved) }
    val save by rememberUpdatedState {
        // Only what was typed: a field left as it was must not take back a note changed meanwhile.
        if (draft != saved) onAct { setNote(seat.id, draft) }
    }
    LifecycleStartEffect(seat.id) { onStopOrDispose { save() } }
    OutlinedTextField(draft, { draft = it }, Modifier.fillMaxWidth(), label = { Text("Note") })
    if (draft != saved) QuietButton("Save note", save)
}
