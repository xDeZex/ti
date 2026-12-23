package orrery.app.ui.agenda

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.OrreryIcons
import orrery.app.ui.design.SearchField
import orrery.app.ui.design.SeatGlyph
import orrery.app.ui.design.tappable
import orrery.app.ui.design.tile
import orrery.catalog.Agenda
import orrery.catalog.AgendaOutcome
import orrery.game.SeatId
import orrery.game.agenda.Choice
import orrery.game.agenda.OpenAgenda
import orrery.game.agenda.agendaCards
import orrery.game.agenda.agendasDone
import orrery.game.agenda.choices
import orrery.game.agenda.suggestions
import orrery.game.agenda.tally
import orrery.game.agenda.voter
import orrery.game.log.GameState
import orrery.game.round.speaker
import orrery.game.setup.nameOf
import orrery.game.setup.seat

/** A list to choose from that is longer than this waits until something is typed. */
private const val SHORT_LIST = 8

internal const val MOST_OFFERED = 6

/** What the card does, when it was picked from the catalog. */
@Composable
internal fun Summary(state: GameState, open: OpenAgenda) {
    open.card
        ?.let { id -> state.agendaCards("").firstOrNull { it.id == id } }
        ?.let { Text(it.summary, style = MaterialTheme.typography.bodyMedium) }
}

@Composable
internal fun Riders(state: GameState, open: OpenAgenda) {
    open.riders.forEach { rider ->
        val called = rider.name.ifEmpty { if (rider.barsVote) "rider" else "" }
        val note = if (called.isEmpty()) "" else " ($called)"
        Marked(
            state,
            rider.seat,
            "${state.nameOf(rider.seat)} predicts ${state.word(rider.prediction)}$note",
            MaterialTheme.typography.bodyLarge,
        )
    }
}

/**
 * The agenda and its votes so far: For and Against beside its name, who or what is elected below it, the most votes
 * first. What does not fit in two lines scrolls, under a chevron.
 */
@Composable
internal fun Standing(
    state: GameState,
    open: OpenAgenda,
    modifier: Modifier = Modifier,
    align: Alignment.Horizontal = Alignment.Start,
) {
    val tally = state.tally()
    val shown = if (open.kind == AgendaOutcome.ForAgainst) {
        listOf(Choice.For, Choice.Against)
    } else {
        tally.keys.sortedByDescending { tally[it] }
    }
    val type = MaterialTheme.typography
    val style = type.titleMedium
    val name = @Composable { Text(title(open.name, state.agendasDone() + 1), style = type.titleLarge) }
    val votes = @Composable {
        shown.forEach {
            Marked(state, (it as? Choice.Player)?.seat, "${state.word(it)} ${tally[it] ?: 0}", style)
        }
    }
    val apart = Arrangement.spacedBy(16.dp, align)
    if (open.kind == AgendaOutcome.ForAgainst || shown.isEmpty()) {
        FlowRow(modifier, apart, itemVerticalAlignment = Alignment.CenterVertically) {
            name()
            if (shown.isEmpty()) Text("No votes yet", style = style)
            votes()
        }
        return
    }
    val scroll = rememberScrollState()
    Column(modifier, horizontalAlignment = align) {
        name()
        Box(Modifier.fillMaxWidth()) {
            FlowRow(Modifier.fillMaxWidth().heightIn(max = 48.dp).verticalScroll(scroll), apart) { votes() }
            if (scroll.canScrollForward) {
                Icon(OrreryIcons.ChevronDown, null, Modifier.align(Alignment.BottomStart).size(20.dp))
            }
        }
    }
}

/** What the voter can back: the two sides, the seats, or a name. */
@Composable
internal fun Choosing(
    state: GameState,
    open: OpenAgenda,
    chosen: Choice?,
    perRow: Int = 2,
    onChoose: (Choice?) -> Unit,
) {
    when (open.kind) {
        AgendaOutcome.ForAgainst, AgendaOutcome.ElectPlayer -> state.choices().chunked(perRow).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { Option(state, it, it == chosen, Modifier.weight(1f)) { onChoose(it) } }
            }
        }

        else -> {
            var typed by remember(open) { mutableStateOf("") }
            val named = state.choices()
            named.chunked(perRow).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach {
                        Option(state, it, it == chosen, Modifier.weight(1f)) {
                            typed = ""
                            onChoose(it)
                        }
                    }
                }
            }
            NameEntry(state, typed, named) {
                typed = it
                onChoose(it.trim().takeIf(String::isNotEmpty)?.let(Choice::Named))
            }
        }
    }
}

/** A field for a name nobody has voted for yet, with what it may be. */
@Composable
internal fun NameEntry(state: GameState, typed: String, named: List<Choice>, onType: (String) -> Unit) {
    val keyboard = LocalSoftwareKeyboardController.current
    SearchField("Name", typed, onType)
    if (typed.isBlank() && state.suggestions("").size > SHORT_LIST) return
    val taken = named.map { state.word(it) } + typed
    val offered = state.suggestions(typed.trim()).filter { it !in taken }.take(MOST_OFFERED)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        offered.forEach {
            Option(state, Choice.Named(it), selected = false, Modifier) {
                keyboard?.hide() // The keyboard makes way for the votes.
                onType(it)
            }
        }
    }
}

/** Whether what is elected is a name that can be typed. */
internal fun OpenAgenda.isNamed() = kind != AgendaOutcome.ForAgainst && kind != AgendaOutcome.ElectPlayer

/** What an election asks; For and Against ask by themselves. */
internal fun OpenAgenda.question() = when (kind) {
    AgendaOutcome.ForAgainst -> null
    AgendaOutcome.ElectPlayer -> "Vote for whom?"
    else -> "Vote for what?"
}

/** Chosen, it has a lighter ground, an outline and a tick: quieter than the brass that casts it. */
@Composable
internal fun Option(state: GameState, choice: Choice, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.tappable().tile(selected).selectable(selected, role = Role.RadioButton, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp),
            Arrangement.spacedBy(8.dp),
            Alignment.CenterVertically,
        ) {
            if (choice is Choice.Player) state.seat(choice.seat)?.let { SeatGlyph(it.color) }
            Text(state.word(choice), style = MaterialTheme.typography.titleLarge)
        }
        // In the corner, where it takes no width from a long name.
        if (selected) Icon(OrreryIcons.Tick, null, Modifier.align(Alignment.TopEnd).padding(4.dp).size(16.dp))
    }
}

/** A line of text, with the glyph of [seat] before it when it is about a player. */
@Composable
internal fun Marked(state: GameState, seat: SeatId?, text: String, style: TextStyle) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        seat?.let(state::seat)?.let { SeatGlyph(it.color) }
        Text(text, style = style)
    }
}

internal fun title(name: String, number: Int) = name.ifEmpty { "Agenda $number" }

internal fun GameState.nameInVote(seat: SeatId) = nameOf(seat) + if (seat == speaker()) " (speaker)" else ""

internal fun GameState.word(choice: Choice) = when (choice) {
    Choice.For -> "For"
    Choice.Against -> "Against"
    is Choice.Player -> nameOf(choice.seat)
    is Choice.Named -> choice.name
}
