package orrery.app.ui.players

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import orrery.app.ui.design.QuietButton
import orrery.game.Seat
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.sheet.setNote
import orrery.game.sheet.sheet

/** Typing stays on the screen until it is saved, so that one note is one act. */
@Composable
internal fun NoteField(state: GameState, seat: Seat, onAct: (Command) -> Unit) {
    val saved = state.sheet(seat.id).note
    // Keyed on the saved note: undo and redo replace what is in the field.
    var draft by rememberSaveable(seat.id.index, saved) { mutableStateOf(saved) }
    OutlinedTextField(draft, { draft = it }, Modifier.fillMaxWidth(), label = { Text("Note") })
    if (draft != saved) QuietButton("Save note", { onAct { setNote(seat.id, draft) } })
}
