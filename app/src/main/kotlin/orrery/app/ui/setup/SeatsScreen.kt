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
import orrery.app.ui.design.Chevron
import orrery.app.ui.design.ListRow
import orrery.app.ui.design.LocalReadOnly
import orrery.app.ui.design.ScrollingPane
import orrery.app.ui.design.SeatState
import orrery.app.ui.design.Section
import orrery.app.ui.design.SwitchRow
import orrery.app.ui.design.TwoPanes
import orrery.app.ui.design.unlessReadOnly
import orrery.catalog.Faction
import orrery.catalog.Ruleset
import orrery.catalog.RulesetConfig
import orrery.game.PlayerColor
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

/**
 * Changes to who sits where, and to what is played, while the game is on. [onSetUpAgain] is there while nothing has been
 * played, and leads back to New game for what cannot be changed here. [aside] stands above the players.
 */
@Composable
fun SeatsScreen(
    state: GameState,
    onAct: (Command) -> Unit,
    onSetUpAgain: (() -> Unit)? = null,
    aside: @Composable () -> Unit = {},
) {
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
        if (onSetUpAgain != null) {
            Section(null) {
                ListRow(
                    "Back to setup",
                    { then(onSetUpAgain) },
                    support = "To change the players, their order or the speaker. " +
                        "This game is deleted, and the archive can bring it back.",
                    trailing = { Chevron() },
                )
            }
        }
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
                        SeatEditor(
                            seat,
                            onRename = { name -> onAct { renameSeat(seat.id, name, seat.name) } },
                            onColor = { then { onAct { recolorSeat(seat.id, it) } } },
                        )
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
            )
            val choose = unlessReadOnly { then { choosingEvents = true } }
            ListRow(ruleset.eventsLabel(), choose, trailing = choose?.let { { Chevron() } })
        }
    }

    val picked = picking?.let(seats::getOrNull)
    if (choosingEvents) {
        EventPicker(
            events = ruleset.galacticEvents(),
            chosen = ruleset.config.galacticEvents,
            // Only what was switched here: another device may have switched another event since this was drawn.
            onChoose = { chosen ->
                val drawn = ruleset.config.galacticEvents
                onAct {
                    val config = setup.ruleset.config
                    val events = config.galacticEvents + (chosen - drawn) - (drawn - chosen)
                    editRuleset(config.copy(galacticEvents = events))
                }
            },
            onBack = { choosingEvents = false },
            inGame = true,
        )
    } else if (picked != null) {
        FactionPicker(
            player = picked.name,
            // Taken ones too: the game is on, so the table is advised and not stopped.
            factions = ruleset.factionsFor(picked),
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
                    aside()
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

/** What [seat] can be given: also the other side of a faction that turns over during the game. */
private fun Ruleset.factionsFor(seat: Seat): List<Faction> {
    val held = seat.faction?.let(::faction) ?: return factions()
    val other = (held.flipsTo ?: held.flipsFrom)?.let(::faction)
    return (factions() + listOfNotNull(held, other)).distinctBy { it.id }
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

/**
 * The name and the colour of an open seat. The name commits once, when the typing is over: on Done, on leaving the
 * field and on leaving the screen. Where nothing can be saved, as when the host is lost, a name being typed waits in sight.
 */
@Composable
private fun SeatEditor(seat: Seat, onRename: (String) -> Unit, onColor: (PlayerColor) -> Unit) {
    // Null while nothing was typed. A name changed from elsewhere, by undo say, drops what was typed.
    val draft = rememberSaveable(seat.name) { mutableStateOf<String?>(null) }
    var typed by draft
    val focus = LocalFocusManager.current
    val readOnly by rememberUpdatedState(LocalReadOnly.current)
    val rename by rememberUpdatedState(onRename)
    // The state itself, not a function: what is left typed must be read from the draft of the moment.
    val latest by rememberUpdatedState(draft)

    fun commit(from: MutableState<String?>) {
        if (readOnly) return
        val entered = from.value ?: return
        from.value = null
        rename(entered)
    }

    DisposableEffect(Unit) { onDispose { commit(latest) } }
    if (readOnly) {
        typed?.takeIf { it != seat.name }?.let { ListRow("Not saved: $it", onClick = null) }
        return
    }
    NameAndColor(seat, onColor) {
        NameInput(
            typed ?: seat.typedName(),
            seat,
            onName = { typed = it },
            modifier = Modifier.onFocusChanged { if (!it.isFocused) commit(draft) },
            keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
        )
    }
}
