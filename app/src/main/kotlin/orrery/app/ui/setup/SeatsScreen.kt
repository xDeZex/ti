package orrery.app.ui.setup

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.text.KeyboardActions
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
import orrery.app.ui.design.ListRow
import orrery.app.ui.design.LocalReadOnly
import orrery.app.ui.design.ScrollingPane
import orrery.app.ui.design.SeatState
import orrery.app.ui.design.Section
import orrery.app.ui.design.SwitchRow
import orrery.app.ui.design.TwoPanes
import orrery.app.ui.design.unlessReadOnly
import orrery.catalog.RulesetConfig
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
    var open by rememberSaveable { mutableStateOf<Int?>(null) } // the seat's index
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

    val readOnly = LocalReadOnly.current
    val players: @Composable () -> Unit = {
        Section("Players") {
            seats.forEach { seat ->
                val index = seat.id.index
                val faction = seat.faction?.let { ruleset.faction(it)?.name }
                val out = state.isEliminated(seat.id)
                key(index) {
                    SeatEntry(
                        seat = seat,
                        state = if (out) SeatState.Out else SeatState.Waiting,
                        support = faction ?: "no faction",
                        open = open == index,
                        onToggle = { then { open = index.takeIf { it != open } } },
                    ) {
                        // Name and colour stand in the row above.
                        if (!readOnly) {
                            NameAndColor(seat, onColor = { then { onAct { recolorSeat(seat.id, it) } } }) {
                                NameField(seat) { name -> onAct { renameSeat(seat.id, name) } }
                            }
                        }
                        FactionRow(index + 1, faction, unlessReadOnly { then { picking = index } })
                        Eliminated(out, fixed = readOnly || state.isOver()) {
                            then { onAct { setEliminated(seat.id, it) } }
                        }
                        if (faction != null) ChecklistRow(index + 1) { then { listing = index } }
                    }
                }
            }
        }
    }
    val game: @Composable () -> Unit = {
        Section("Game") {
            GameOptions(
                ruleset,
                onChange = unlessReadOnly { change: (RulesetConfig) -> RulesetConfig ->
                    then { onAct { editRuleset(change(setup.ruleset.config)) } }
                },
                onEvents = unlessReadOnly { then { choosingEvents = true } },
            )
        }
    }

    val picked = picking?.let(seats::getOrNull)
    if (choosingEvents) {
        EventPicker(
            events = ruleset.galacticEvents(),
            chosen = ruleset.config.galacticEvents,
            onChoose = { chosen -> onAct { editRuleset(setup.ruleset.config.copy(galacticEvents = chosen)) } },
            onBack = { choosingEvents = false },
            inGame = true,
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
            inGame = true,
        )
    } else {
        BackHandler(enabled = open != null) { then { open = null } }
        pages.SaveableStateProvider("form") {
            TwoPanes(side = { game() }) {
                ScrollingPane { expanded ->
                    players()
                    if (!expanded) game()
                }
            }
        }
    }

    listing?.let { seats.getOrNull(it) }?.let { seat ->
        state.checklist(seat.id)?.let { ChecklistDialog(it) { listing = null } }
    }
}

/** Out of the game, and back with a second tap; once that is [fixed], as when the game is over, it only says so. */
@Composable
private fun Eliminated(out: Boolean, fixed: Boolean, onChange: (Boolean) -> Unit) {
    if (fixed) {
        ListRow("Eliminated", onClick = null, support = if (out) "Yes" else "No")
    } else {
        SwitchRow("Eliminated", out, onChange)
    }
}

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
        keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
    )
}
