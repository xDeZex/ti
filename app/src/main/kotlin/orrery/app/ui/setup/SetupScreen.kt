package orrery.app.ui.setup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlin.random.Random
import orrery.app.DraftedTable
import orrery.app.ui.design.Page
import orrery.app.ui.design.PrimaryButton
import orrery.app.ui.design.Problem
import orrery.app.ui.design.QuietButton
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
 * holds the seats of the game started last, empty before the first. [saved] is what [onDraft] was given last, so that
 * what was entered is there again; [onDraft] hears null when nothing is entered. [drafted] fills the form in from a
 * finished galaxy draft, before [saved].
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
) {
    var draft by rememberSaveable(stateSaver = Draft.Saver) {
        mutableStateOf(drafted?.let(Draft()::drafted) ?: Draft.read(saved, catalog) ?: Draft())
    }
    // Kept as it is entered, so that neither leaving nor a killed process loses it.
    LaunchedEffect(draft) { onDraft(draft.takeIf { it != Draft() }?.write()) }
    var startedOver by remember { mutableStateOf<Draft?>(null) }
    var coloring by rememberSaveable { mutableStateOf<Int?>(null) } // the seat's index
    var picking by rememberSaveable { mutableStateOf<Int?>(null) } // the seat's index
    var listing by rememberSaveable { mutableStateOf<Int?>(null) } // the seat's index
    var choosingEvents by rememberSaveable { mutableStateOf(false) }
    var failure by remember { mutableStateOf<String?>(null) }
    val ruleset = Ruleset(draft.config, catalog)
    // The form keeps its scroll position while a faction is picked.
    val pages = rememberSaveableStateHolder()
    val drag = remember { SeatDrag() }

    fun move(from: Int, to: Int) {
        draft = draft.moved(from, to)
        coloring = null
    }

    fun play(config: RulesetConfig) {
        draft = draft.playing(config, catalog)
    }

    val options: @Composable ColumnScope.() -> Unit = {
        QuietButton("Back", onBack)
        Text("New game", style = MaterialTheme.typography.displaySmall)
        val before = startedOver
        if (draft != Draft()) {
            QuietButton("Start over", {
                startedOver = draft
                draft = Draft()
                coloring = null
            })
        } else if (before != null) {
            QuietButton("Undo start over", { draft = before })
        }
        if (lastGroup.isNotEmpty()) {
            QuietButton("Same group as last time", {
                draft = draft.seating(lastGroup)
                coloring = null
            })
        }
        Chips {
            SEAT_COUNTS.forEach { Chip("$it players", it == draft.count) { draft = draft.copy(count = it) } }
        }
        GameOptions(ruleset, onChange = { play(it(draft.config)) }, onEvents = { choosingEvents = true })
    }
    val players: @Composable ColumnScope.() -> Unit = {
        Text("Clockwise around the table", style = MaterialTheme.typography.bodyLarge)
        Chips {
            QuietButton("Random speaker", { draft = draft.copy(speaker = randomSpeaker(draft.count, random)) })
            QuietButton("Random factions", { draft = draft.randomRest(ruleset, random) })
            OFFERS.forEach { QuietButton("Pick from $it", { draft = draft.offer(it, ruleset, random) }) }
        }
        draft.table.forEach { seat ->
            SeatRow(
                seat = seat,
                faction = seat.faction?.let { ruleset.faction(it)?.name },
                coloring = coloring == seat.id.index,
                name = {
                    NameInput(seat.name, seat, onName = { name ->
                        draft =
                            draft.copy(seats = draft.seats.map { if (it.id == seat.id) it.copy(name = name) else it })
                    })
                },
                onColoring = { coloring = seat.id.index.takeIf { it != coloring } },
                onColor = {
                    draft = draft.copy(seats = draft.seats.recolored(seat.id, it))
                    coloring = null
                },
                onFaction = { picking = seat.id.index },
                onChecklist = { listing = seat.id.index },
                modifier = drag.row(seat.id.index),
            ) {
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    val speaker = seat.id == draft.firstSpeaker
                    Chip("Speaker", speaker, "Speaker: player ${seat.id.index + 1}") {
                        draft = draft.copy(speaker = seat.id)
                    }
                    Spacer(Modifier.weight(1f))
                    MoveControls(seat.id.index, draft.count, drag, ::move)
                }
                val offered = draft.offered(seat, ruleset)
                if (offered.isNotEmpty()) {
                    Chips {
                        offered.forEach { faction ->
                            Chip(faction.name, false) { draft = draft.choose(seat.id, faction.id, ruleset) }
                        }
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
        pages.SaveableStateProvider("form") {
            SetupForm(options, players, tableAdvice(draft.players, ruleset), failure) {
                failure =
                    onStart(draft.create())
            }
        }
    } else {
        val taken = draft.table.filter { it.id != seat.id }.mapNotNull { it.faction }.toSet()
        FactionPicker(
            player = seat.name.trim().ifEmpty { "Player ${seat.id.index + 1}" },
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

/** Below Start: what the table may want to know never stands in its way. */
@Composable
private fun Notes(advice: List<Advice>, failure: String?) {
    failure?.let { Problem(it) }
    advice.forEach { Text(it.text, style = MaterialTheme.typography.bodyLarge) }
}

@Composable
private fun SetupForm(
    options: @Composable ColumnScope.() -> Unit,
    players: @Composable ColumnScope.() -> Unit,
    advice: List<Advice>,
    failure: String?,
    onStart: () -> Unit,
) {
    Page { expanded ->
        if (expanded) {
            Row(horizontalArrangement = Arrangement.spacedBy(48.dp)) {
                Column(Modifier.weight(1f), Arrangement.spacedBy(16.dp)) {
                    options()
                    PrimaryButton("Start", onStart)
                    Notes(advice, failure)
                }
                Column(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) { players() }
            }
        } else {
            options()
            // Above the names: with the defaults nobody has to scroll.
            PrimaryButton("Start", onStart, Modifier.fillMaxWidth())
            Notes(advice, failure)
            players()
        }
    }
}
