package orrery.app.ui.setup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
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
import orrery.app.ui.design.LocalExpanded
import orrery.app.ui.design.PrimaryButton
import orrery.app.ui.design.Problem
import orrery.app.ui.design.QuietButton
import orrery.app.ui.design.ScrollingPane
import orrery.app.ui.design.Window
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
 * kept aside, and is what [onDraft] hears last once the game starts.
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
) {
    var draft by rememberSaveable(stateSaver = Draft.Saver) {
        val kept = Draft.read(saved, catalog) ?: Draft()
        mutableStateOf(drafted?.let(kept::drafted) ?: kept)
    }
    // Kept as it is entered, so that neither leaving nor a killed process loses it.
    LaunchedEffect(draft) { onDraft(draft.takeIf { it != Draft() }?.write()) }
    var startedOver by remember { mutableStateOf<Draft?>(null) }
    var wentBack by remember { mutableStateOf<Draft?>(null) } // the form left for the one before the draft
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
        if (draft.entered) {
            QuietButton("Start over", {
                startedOver = draft
                draft = Draft(replaced = draft.replaced)
                coloring = null
            })
        } else if (before != null) {
            QuietButton("Undo start over", { draft = before })
        }
        val earlier = draft.replaced
        val left = wentBack
        if (left != null && draft == left.replaced) {
            QuietButton("Undo going back", { draft = left })
        } else if (earlier != null) {
            QuietButton("Back to the form before the draft", {
                wentBack = draft
                draft = earlier
                coloring = null
            })
        }
        if (lastGroup.isNotEmpty()) {
            QuietButton("Same group as last time", {
                draft = draft.seating(lastGroup)
                lastConfig?.let(::play)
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
                failure = onStart(draft.create())
                // Starting clears what setup kept; what the draft pushed aside is for the next time.
                if (failure == null) draft.replaced?.let { onDraft(it.write()) }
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

/** Start, always in reach below what scrolls; above it why there is no game yet and what the table may want to know. */
@Composable
private fun Start(advice: List<Advice>, failure: String?, onStart: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = if (LocalExpanded.current) 32.dp else 16.dp, vertical = 8.dp),
        Arrangement.spacedBy(8.dp),
    ) {
        failure?.let { Problem(it) }
        advice.forEach { Text(it.text, style = MaterialTheme.typography.bodyLarge) }
        PrimaryButton("Start", onStart, Modifier.fillMaxWidth())
    }
}

@Composable
private fun SetupForm(
    options: @Composable ColumnScope.() -> Unit,
    players: @Composable ColumnScope.() -> Unit,
    advice: List<Advice>,
    failure: String?,
    onStart: () -> Unit,
) {
    Window {
        Row(Modifier.safeDrawingPadding()) {
            val expanded = LocalExpanded.current
            Column(Modifier.weight(1f)) {
                Box(Modifier.weight(1f)) {
                    ScrollingPane {
                        options()
                        if (!expanded) players()
                    }
                }
                Start(advice, failure, onStart)
            }
            if (expanded) Box(Modifier.weight(1f)) { ScrollingPane { players() } }
        }
    }
}
