package orrery.app.ui.setup

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.text.KeyboardActions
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
import kotlin.random.Random
import orrery.app.DraftSeed
import orrery.app.DraftedTable
import orrery.app.ui.design.Chevron
import orrery.app.ui.design.ListRow
import orrery.app.ui.design.MenuAct
import orrery.app.ui.design.Padded
import orrery.app.ui.design.SeatState
import orrery.app.ui.design.Section
import orrery.app.ui.design.Segments
import orrery.app.ui.design.TextAction
import orrery.app.ui.design.TimerOptions
import orrery.catalog.Catalog
import orrery.catalog.Ruleset
import orrery.catalog.RulesetConfig
import orrery.galaxy.PLAYERS
import orrery.game.Seat
import orrery.game.clock.TimerRules
import orrery.game.event.GameEvent
import orrery.game.setup.SEAT_COUNTS
import orrery.game.setup.checklist
import orrery.game.setup.randomSpeaker
import orrery.game.setup.tableAdvice

private val OFFERS = listOf(2, 3)

/**
 * [onStart] gets the first act of the new game and answers with null, or with why the game did not start. [lastGroup]
 * holds the seats of the game started last, empty before the first, [lastConfig] what it was played with, null when
 * that is not known, and [lastTimer] what its turn timer allowed, null when it had none. [saved] is what [onDraft]
 * was given last, so that what was entered is there again; [onDraft] hears null when nothing is entered. [drafted]
 * fills the form in from a finished galaxy draft; the form in [saved] is then kept aside, and is what [onDraft] hears
 * last once the game starts; [onDrafted] hears that the form has taken it. [onDraftFirst] goes to the draft, with
 * what it can take from the form. [beforeStart] is given what starts the game, for when nothing stands in the way of
 * it.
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
    onDraftFirst: (DraftSeed) -> Unit = {},
    onDrafted: () -> Unit = {},
    lastTimer: TimerRules? = null,
    beforeStart: (start: () -> Unit) -> Unit = { it() },
) {
    var draft by rememberSaveable(stateSaver = SetupDraft.Saver) {
        val kept = SetupDraft.read(saved, catalog) ?: SetupDraft()
        mutableStateOf(drafted?.let { kept.drafted(it, catalog) } ?: kept)
    }
    // Kept as it is entered, so that neither leaving nor a killed process loses it.
    LaunchedEffect(draft) { onDraft(draft.takeIf { it != SetupDraft() }?.write()) }
    // Once taken into the form it is done with, or coming back here would fill it in over what was changed since.
    LaunchedEffect(drafted) { if (drafted != null) onDrafted() }
    var startedOver by remember { mutableStateOf<SetupDraft?>(null) }
    var switchedOff by remember { mutableStateOf<TimerRules?>(null) } // what the timer's switch gives back
    var dealt by remember { mutableStateOf<Pair<SetupDraft, SetupDraft>?>(null) } // before and after random factions
    var wentBack by remember { mutableStateOf<SetupDraft?>(null) } // the form left for the one that was kept aside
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

    fun goBack(earlier: SetupDraft) {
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
                    draft = SetupDraft(replaced = draft.replaced, afterGroup = draft.afterGroup)
                    open = null
                },
            )
        } else if (before != null) {
            add(MenuAct("Undo start over") { draft = before })
        }
        // Offered until a faction is changed; what else was entered since stays.
        dealt?.let { (before, after) ->
            if (draft.factionsOf(after) == draft) {
                add(MenuAct("Undo random factions") { draft = draft.factionsOf(before) })
            }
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
                    { draft = draft.seating(lastGroup, lastConfig, lastTimer, catalog) },
                    trailing = { Chevron() },
                )
                if (earlier != null && draft.afterGroup) ListRow("Undo same players", { goBack(earlier) })
            }
        }
    }
    val game: @Composable () -> Unit = {
        // The events stand in the heading: a row more would push the seats out of sight on a phone.
        Section("Game", action = { TextAction(ruleset.eventsLabel(), { choosingEvents = true }) }) {
            Setting("Players") {
                Segments(
                    options = SEAT_COUNTS.toList(),
                    selected = draft.count,
                    label = { "$it" },
                    onSelect = { draft = draft.copy(count = it) },
                    description = { "$it players" },
                )
            }
            GameOptions(ruleset, onChange = { play(it(draft.config)) })
        }
        Section("Time") {
            TimerOptions(draft.timer, switchedOff ?: TimerRules.Default) { change ->
                val next = change(draft.timer)
                if (next == null) switchedOff = draft.timer
                draft = draft.copy(timer = next)
            }
        }
    }
    val players: @Composable () -> Unit = {
        val lots = listOf(
            MenuAct("Random speaker") { draft = draft.copy(speaker = randomSpeaker(draft.count, random)) },
            MenuAct("Random factions") {
                val before = draft
                draft = draft.randomRest(ruleset, random)
                dealt = before to draft
            },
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
                            draft = draft.recolored(seat.id, it)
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
                                onName = { draft = draft.renamed(seat.id, it) },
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
                    beforeStart {
                        failure = onStart(draft.create())
                        // Starting clears what setup kept; what was pushed aside is for the next time.
                        if (failure == null) draft.replaced?.takeIf { it != SetupDraft() }?.let { onDraft(it.write()) }
                    }
                },
                players = players,
                before = {
                    group()
                    game()
                },
                after = {
                    Section("Rather draft?") {
                        val seed = DraftSeed(
                            draft.table.map { it.name.trim() },
                            draft.config.pok,
                            draft.config.thundersEdge,
                        )
                        ListRow(
                            "Draft map, factions and seats",
                            { onDraftFirst(seed) },
                            support = "For $PLAYERS players".let {
                                if (draft.count == PLAYERS) it else "$it, not ${draft.count}"
                            },
                            trailing = { Chevron() },
                        )
                    }
                },
            )
        }
    } else {
        val others = draft.table.filter { it.id != seat.id }
        val free = ruleset.factions(others.mapNotNull { it.faction }.toSet())
        FactionPicker(
            player = draft.players[seat.id.index].name,
            factions = free,
            taken = (ruleset.factions() - free.toSet()).map { gone ->
                gone to others.find { it.faction == gone.id }?.let { draft.players[it.id.index].name }
            },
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
