package orrery.app.ui.setup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.ScrollingPane
import orrery.app.ui.design.touchTarget
import orrery.game.Seat
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.log.setEliminated
import orrery.game.score.isOver
import orrery.game.setup.checklist
import orrery.game.setup.editRuleset
import orrery.game.setup.isEliminated
import orrery.game.setup.recolorSeat
import orrery.game.setup.renameSeat
import orrery.game.setup.setFaction

/** Changes to who sits where, and to what is played, while the game is on. */
@Composable
fun SeatsScreen(state: GameState, onAct: (Command) -> Unit) {
    var coloring by rememberSaveable { mutableStateOf<Int?>(null) } // the seat's index
    var picking by rememberSaveable { mutableStateOf<Int?>(null) } // the seat's index
    var listing by rememberSaveable { mutableStateOf<Int?>(null) } // the seat's index
    var choosingEvents by rememberSaveable { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    // The form keeps its scroll position while a faction or the events are picked.
    val pages = rememberSaveableStateHolder()
    val ruleset = state.setup.ruleset
    val seats = state.setup.seats

    // A name still being typed is committed before anything else is done.
    fun then(action: () -> Unit) {
        focus.clearFocus()
        action()
    }

    val players: @Composable ColumnScope.() -> Unit = {
        seats.forEach { seat ->
            val index = seat.id.index
            key(index) {
                SeatRow(
                    seat = seat,
                    faction = seat.faction?.let { ruleset.faction(it)?.name },
                    coloring = coloring == index,
                    name = { NameField(seat) { name -> onAct { renameSeat(seat.id, name) } } },
                    onColoring = { then { coloring = index.takeIf { it != coloring } } },
                    onColor = { color ->
                        then {
                            onAct { recolorSeat(seat.id, color) }
                            coloring = null
                        }
                    },
                    onFaction = { then { picking = index } },
                    onChecklist = { then { listing = index } },
                ) {
                    val out = state.isEliminated(seat.id)
                    EliminatedChip(seat, out, enabled = !state.isOver()) {
                        then { onAct { setEliminated(seat.id, !out) } }
                    }
                }
            }
        }
    }
    val game: @Composable ColumnScope.() -> Unit = {
        Text("Game", style = MaterialTheme.typography.headlineMedium)
        GameOptions(
            ruleset,
            onChange = { change -> then { onAct { editRuleset(change(setup.ruleset.config)) } } },
            onEvents = { then { choosingEvents = true } },
        )
    }

    val picked = picking?.let(seats::getOrNull)
    if (choosingEvents) {
        EventPicker(
            events = ruleset.galacticEvents(),
            chosen = ruleset.config.galacticEvents,
            onChoose = { chosen -> onAct { editRuleset(setup.ruleset.config.copy(galacticEvents = chosen)) } },
            onBack = { choosingEvents = false },
        )
    } else if (picked != null) {
        FactionPicker(
            player = picked.name,
            // Taken ones too: the game is on, so the table is advised and not stopped.
            factions = ruleset.factions(),
            chosen = picked.faction,
            onChoose = { faction ->
                onAct { setFaction(picked.id, faction) }
                picking = null
            },
            onBack = { picking = null },
        )
    } else {
        pages.SaveableStateProvider("form") {
            ScrollingPane { expanded ->
                Text("Seats", style = MaterialTheme.typography.headlineLarge)
                if (expanded) {
                    Row(horizontalArrangement = Arrangement.spacedBy(48.dp)) {
                        Column(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) { players() }
                        Column(Modifier.weight(1f), Arrangement.spacedBy(16.dp)) { game() }
                    }
                } else {
                    players()
                    game()
                }
            }
        }
    }

    listing?.let { seats.getOrNull(it) }?.let { seat ->
        state.checklist(seat.id)?.let { ChecklistDialog(it) { listing = null } }
    }
}

/** Out of the game, and back with a second tap. */
@Composable
private fun EliminatedChip(seat: Seat, out: Boolean, enabled: Boolean, onClick: () -> Unit) = FilterChip(
    out,
    onClick,
    { Text("Eliminated") },
    Modifier.heightIn(min = touchTarget()).semantics { contentDescription = "${seat.name} eliminated" },
    enabled,
)

/** Commits once, when the typing is over: on Done, on leaving the field and on leaving the screen. */
@Composable
private fun NameField(seat: Seat, onRename: (String) -> Unit) {
    // Null while nothing was typed. A name changed from elsewhere, by undo say, drops what was typed.
    val draft = rememberSaveable(seat.name) { mutableStateOf<String?>(null) }
    var typed by draft
    val focus = LocalFocusManager.current
    val rename by rememberUpdatedState(onRename)
    // The state itself, not a function: what is left typed must be read from the draft of the moment.
    val latest by rememberUpdatedState(draft)

    fun commit(from: MutableState<String?>) {
        val entered = from.value ?: return
        from.value = null
        rename(entered)
    }

    DisposableEffect(Unit) { onDispose { commit(latest) } }
    NameInput(
        typed ?: seat.name,
        seat,
        onName = { typed = it },
        modifier = Modifier.onFocusChanged { if (!it.isFocused) commit(draft) },
        imeAction = ImeAction.Done,
        keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
    )
}
