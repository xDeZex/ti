package orrery.app.ui.setup

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import kotlin.random.Random
import orrery.app.DraftedTable
import orrery.app.ui.design.ActionPane
import orrery.app.ui.design.Chevron
import orrery.app.ui.design.ListRow
import orrery.app.ui.design.LocalExpanded
import orrery.app.ui.design.MenuAct
import orrery.app.ui.design.NoAction
import orrery.app.ui.design.Padded
import orrery.app.ui.design.PrimaryButton
import orrery.app.ui.design.Problem
import orrery.app.ui.design.SeatState
import orrery.app.ui.design.SecondaryButton
import orrery.app.ui.design.Section
import orrery.app.ui.design.Segments
import orrery.app.ui.design.TextAction
import orrery.app.ui.design.ToggleChip
import orrery.app.ui.design.TopBar
import orrery.app.ui.design.TwoPanes
import orrery.app.ui.design.Window
import orrery.app.ui.design.grouped
import orrery.app.ui.design.touchTarget
import orrery.catalog.Catalog
import orrery.catalog.Ruleset
import orrery.catalog.RulesetConfig
import orrery.game.Seat
import orrery.game.event.GameEvent
import orrery.game.log.Advice
import orrery.game.setup.SEAT_COUNTS
import orrery.game.setup.checklist
import orrery.game.setup.randomSpeaker
import orrery.game.setup.recolored
import orrery.game.setup.tableAdvice

private val OFFERS = listOf(2, 3)

/**
 * [onStart] gets the first act of the new game and answers with null, or with why the game did not start. [lastGroup]
 * holds the seats of the game started last, empty before the first, and [lastConfig] what it was played with, null when
 * that is not known. [saved] is what [onDraft] was given last, so that what was entered is there again; [onDraft] hears
 * null when nothing is entered. [drafted] fills the form in from a finished galaxy draft; the form in [saved] is then
 * kept aside, and is what [onDraft] hears last once the game starts. [onDraftFirst] goes to the draft.
 */
@Composable
fun SetupScreen(
    catalog: Catalog,
    lastGroup: List<Seat>,
    onStart: (List<GameEvent>) -> String?,
    onBack: () -> Unit,
    random: Random = Random.Default,
    saved: String? = null,
    onDraft: (String?) -> Unit = {},
    drafted: DraftedTable? = null,
    lastConfig: RulesetConfig? = null,
    onDraftFirst: () -> Unit = {},
) {
    var draft by rememberSaveable(stateSaver = Draft.Saver) {
        val kept = Draft.read(saved, catalog) ?: Draft()
        mutableStateOf(drafted?.let(kept::drafted) ?: kept)
    }
    // Kept as it is entered, so that neither leaving nor a killed process loses it.
    LaunchedEffect(draft) { onDraft(draft.takeIf { it != Draft() }?.write()) }
    var startedOver by remember { mutableStateOf<Draft?>(null) }
    var wentBack by remember { mutableStateOf<Draft?>(null) } // the form left for the one that was kept aside
    var open by rememberSaveable { mutableStateOf<Int?>(null) } // the seat's index
    var picking by rememberSaveable { mutableStateOf<Int?>(null) } // the seat's index
    var listing by rememberSaveable { mutableStateOf<Int?>(null) } // the seat's index
    var choosingEvents by rememberSaveable { mutableStateOf(false) }
    var failure by remember { mutableStateOf<String?>(null) }
    // The seat that the keyboard's Next has just opened, for its field to take the focus.
    var next by remember { mutableStateOf<Int?>(null) }
    val focus = LocalFocusManager.current
    val ruleset = Ruleset(draft.config, catalog)
    // The form keeps its scroll position while a faction is picked.
    val pages = rememberSaveableStateHolder()

    fun move(from: Int, to: Int) {
        draft = draft.moved(from, to)
        open = to
    }

    fun play(config: RulesetConfig) {
        draft = draft.playing(config, catalog)
    }

    fun goBack(earlier: Draft) {
        wentBack = draft
        draft = earlier
    }

    val earlier = draft.replaced
    val acts = buildList {
        val before = startedOver
        if (draft.entered) {
            add(
                MenuAct("Start over") {
                    startedOver = draft
                    draft = Draft(replaced = draft.replaced, afterGroup = draft.afterGroup)
                    open = null
                },
            )
        } else if (before != null) {
            add(MenuAct("Undo start over") { draft = before })
        }
        val left = wentBack
        if (left != null && draft == left.replaced) {
            add(MenuAct("Undo going back") { draft = left })
        } else if (earlier != null && !draft.afterGroup) {
            add(MenuAct("Back to the form before the draft") { goBack(earlier) })
        }
    }

    val group: @Composable () -> Unit = {
        if (lastGroup.isNotEmpty()) {
            Section("Same players as last time") {
                ListRow(
                    lastGroup.joinToString { it.name },
                    { draft = draft.seating(lastGroup, lastConfig, catalog) },
                    trailing = { Chevron() },
                )
                if (earlier != null && draft.afterGroup) ListRow("Undo same players", { goBack(earlier) })
            }
        }
    }
    val game: @Composable () -> Unit = {
        Section("Game", action = if (LocalExpanded.current) ({ NoAction() }) else null) {
            Setting("Players") {
                Segments(
                    options = SEAT_COUNTS.toList(),
                    selected = draft.count,
                    label = { "$it" },
                    onSelect = { draft = draft.copy(count = it) },
                    description = { "$it players" },
                )
            }
            GameOptions(ruleset, onChange = { play(it(draft.config)) }, onEvents = { choosingEvents = true })
        }
    }
    val players: @Composable () -> Unit = {
        val lots = listOf(
            MenuAct("Random speaker") { draft = draft.copy(speaker = randomSpeaker(draft.count, random)) },
            MenuAct("Random factions") { draft = draft.randomRest(ruleset, random) },
        ) + OFFERS.map { MenuAct("Pick from $it") { draft = draft.offer(it, ruleset, random) } }
        Section("Players", action = { DrawLots(lots) }) {
            Padded { Text("Clockwise around the table", style = MaterialTheme.typography.bodyMedium) }
            draft.table.forEach { seat ->
                val index = seat.id.index
                val number = index + 1
                val faction = seat.faction?.let { ruleset.faction(it)?.name }
                val speaker = seat.id == draft.firstSpeaker
                key(index) {
                    SeatEntry(
                        seat = seat.copy(name = draft.players[index].name),
                        state = SeatState.Waiting,
                        support = listOfNotNull("Speaker".takeIf { speaker }, faction ?: "no faction")
                            .joinToString(" · "),
                        open = open == index,
                        onToggle = {
                            focus.clearFocus()
                            open = index.takeIf { it != open }
                        },
                        under = {
                            val offered = draft.offered(seat, ruleset)
                            if (offered.isNotEmpty()) {
                                Offers(offered.map { it.name }) {
                                    draft = draft.choose(seat.id, offered[it].id, ruleset)
                                }
                            }
                        },
                    ) {
                        NameAndColor(seat, onColor = {
                            draft = draft.copy(seats = draft.seats.recolored(seat.id, it))
                        }) {
                            val field = remember { FocusRequester() }
                            LaunchedEffect(next) {
                                if (next == index) {
                                    field.requestFocus()
                                    next = null
                                }
                            }
                            val last = index == draft.count - 1
                            NameInput(
                                seat.name,
                                seat,
                                onName = { name ->
                                    draft = draft.copy(
                                        seats = draft.seats.map { if (it.id == seat.id) it.copy(name = name) else it },
                                    )
                                },
                                modifier = Modifier.focusRequester(field),
                                imeAction = if (last) ImeAction.Done else ImeAction.Next,
                                keyboardActions = KeyboardActions(
                                    onNext = {
                                        next = index + 1
                                        open = index + 1
                                    },
                                    onDone = { focus.clearFocus() },
                                ),
                            )
                        }
                        FactionRow(number, faction) { picking = index }
                        ListRow(
                            "Speaker",
                            { draft = draft.copy(speaker = seat.id) },
                            // Said, and shown by the tick: the outline is the open seat's.
                            Modifier.semantics {
                                contentDescription = "Speaker: player $number"
                                selected = speaker
                            },
                            support = if (speaker) "Picks first" else null,
                            trailing = if (speaker) ({ Tick() }) else null,
                        )
                        Moves(number, draft.count) { by -> move(index, index + by) }
                        if (faction != null) ChecklistRow(number) { listing = index }
                    }
                }
            }
        }
    }
    val seat = picking?.let { draft.seats[it] }
    if (choosingEvents) {
        EventPicker(
            events = ruleset.galacticEvents(),
            chosen = draft.config.galacticEvents,
            // Not through play(): what was dealt stays.
            onChoose = { draft = draft.copy(config = draft.config.copy(galacticEvents = it)) },
            onBack = { choosingEvents = false },
        )
    } else if (seat == null) {
        // A seat that a lower count took from the table stays open for its return, but is not there to close.
        BackHandler(enabled = open.let { it != null && it < draft.count }) {
            focus.clearFocus()
            open = null
        }
        pages.SaveableStateProvider("form") {
            SetupForm(
                support = "${draft.count} players · ${draft.config.vpTarget} points",
                acts = acts,
                advice = tableAdvice(draft.players, ruleset),
                failure = failure,
                onBack = onBack,
                onStart = {
                    failure = onStart(draft.create())
                    // Starting clears what setup kept; what was pushed aside is for the next time.
                    if (failure == null) draft.replaced?.takeIf { it != Draft() }?.let { onDraft(it.write()) }
                },
                players = players,
                before = {
                    group()
                    game()
                },
                after = {
                    Section("Rather draft?") {
                        ListRow("Draft map, factions and seats", onDraftFirst, trailing = { Chevron() })
                    }
                },
            )
        }
    } else {
        val taken = draft.table.filter { it.id != seat.id }.mapNotNull { it.faction }.toSet()
        FactionPicker(
            player = draft.players[seat.id.index].name,
            factions = ruleset.factions(taken),
            chosen = seat.faction,
            onChoose = {
                draft = draft.choose(seat.id, it, ruleset)
                picking = null
            },
            onBack = { picking = null },
            onRandom = {
                draft = draft.random(seat.id, ruleset, random)
                picking = null
            },
        )
    }
    listing?.let { draft.seats[it].faction }?.let(ruleset::checklist)?.let { ChecklistDialog(it) { listing = null } }
}

/**
 * The form between its top bar and its dock: [before], the [players] and [after] in one column, or the players beside
 * the rest on a tablet. Above Start stand why there is no game yet and what the table may want to know.
 */
@Composable
private fun SetupForm(
    support: String,
    acts: List<MenuAct>,
    advice: List<Advice>,
    failure: String?,
    onBack: () -> Unit,
    onStart: () -> Unit,
    before: @Composable () -> Unit,
    players: @Composable () -> Unit,
    after: @Composable () -> Unit,
) = Window {
    Column(Modifier.safeDrawingPadding()) {
        TopBar("New game", onBack, support, acts)
        Box(Modifier.weight(1f)) {
            TwoPanes(side = players) {
                ActionPane(
                    dock = {
                        if (failure != null || advice.isNotEmpty()) {
                            Tiles {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    failure?.let { Problem(it) }
                                    advice.forEach { Text(it.text, style = MaterialTheme.typography.bodyMedium) }
                                }
                            }
                        }
                        Acts(secondary = null) { PrimaryButton("Start", onStart) }
                    },
                ) { expanded ->
                    before()
                    if (!expanded) players()
                    after()
                }
            }
        }
    }
}

/** The ways to leave a choice to chance. */
@Composable
private fun DrawLots(acts: List<MenuAct>) = Box {
    var open by remember { mutableStateOf(false) }
    TextAction("Draw lots", { open = true })
    DropdownMenu(open, { open = false }, Modifier.grouped()) {
        acts.forEach { act ->
            DropdownMenuItem(
                text = { Text(act.text, style = MaterialTheme.typography.bodyLarge) },
                onClick = {
                    open = false
                    act.run()
                },
                Modifier.heightIn(min = touchTarget()),
            )
        }
    }
}

/** What "Pick from N" dealt to a seat: a tap takes one. */
@Composable
private fun Offers(factions: List<String>, onTake: (Int) -> Unit) = Padded {
    Text("Take one:", style = MaterialTheme.typography.bodyMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        factions.forEachIndexed { index, name -> ToggleChip(name, on = false) { onTake(index) } }
    }
}

/** One place up or down the table order; [onMove] gets -1 or 1. */
@Composable
private fun Moves(number: Int, count: Int, onMove: (Int) -> Unit) = Padded {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(Triple("Move up", "Move player $number up", -1), Triple("Move down", "Move player $number down", 1))
            .forEach { (text, description, by) ->
                SecondaryButton(
                    text,
                    { onMove(by) },
                    Modifier.weight(1f).semantics { contentDescription = description },
                    enabled = number - 1 + by in 0 until count,
                )
            }
    }
}
