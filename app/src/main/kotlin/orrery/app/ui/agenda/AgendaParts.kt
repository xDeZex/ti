package orrery.app.ui.agenda

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.NameSize
import orrery.app.ui.design.OrreryIcons
import orrery.app.ui.design.SearchField
import orrery.app.ui.design.SeatGlyph
import orrery.app.ui.design.WholeName
import orrery.app.ui.design.holdsName
import orrery.app.ui.design.line
import orrery.app.ui.design.tappable
import orrery.app.ui.design.tile
import orrery.catalog.Agenda
import orrery.catalog.AgendaOutcome
import orrery.game.SeatId
import orrery.game.agenda.Choice
import orrery.game.agenda.OpenAgenda
import orrery.game.agenda.agendasDone
import orrery.game.agenda.choices
import orrery.game.agenda.openCard
import orrery.game.agenda.suggestions
import orrery.game.agenda.talliedChoices
import orrery.game.agenda.tally
import orrery.game.agenda.voter
import orrery.game.agenda.word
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
    state.openCard(open)?.let { Text(it.summary, style = MaterialTheme.typography.bodyMedium) }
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
    tallied: Boolean = true,
) {
    val shown = if (open.kind == AgendaOutcome.ForAgainst) {
        val tally = state.tally()
        listOf(Choice.For, Choice.Against).map { it to (tally[it] ?: 0) }
    } else {
        state.talliedChoices()
    }
    val type = MaterialTheme.typography
    val style = type.titleMedium
    val name = @Composable { Text(title(open.name, state.agendasDone() + 1), style = type.titleLarge) }
    val votes = @Composable {
        shown.forEach { (choice, votes) ->
            Marked(state, (choice as? Choice.Player)?.seat, "${state.word(choice)} $votes", style)
        }
    }
    val apart = Arrangement.spacedBy(16.dp, align)
    if (!tallied) {
        Box(modifier, contentAlignment = if (align == Alignment.End) Alignment.TopEnd else Alignment.TopStart) {
            name()
        }
        return
    }
    if (open.kind == AgendaOutcome.ForAgainst || shown.isEmpty()) {
        FlowRow(modifier, apart, itemVerticalAlignment = Alignment.CenterVertically) {
            name()
            if (shown.isEmpty()) Text("No votes yet", style = style)
            votes()
        }
        return
    }
    Column(modifier, horizontalAlignment = align) {
        name()
        Tally(apart, style.line() * 2) { votes() }
    }
}

/** Who has how many, in [height] at most; what is below that scrolls, under a chevron beside it. */
@Composable
private fun Tally(apart: Arrangement.Horizontal, height: Dp, votes: @Composable () -> Unit) {
    val scroll = rememberScrollState()
    Box(Modifier.fillMaxWidth()) {
        FlowRow(Modifier.fillMaxWidth().heightIn(max = height).verticalScroll(scroll).padding(end = 24.dp), apart) {
            votes()
        }
        if (scroll.canScrollForward) {
            Icon(OrreryIcons.ChevronDown, null, Modifier.align(Alignment.BottomEnd).size(20.dp))
        }
    }
}

/** All of an election's tally, the most votes first, for where it has room of its own. */
@Composable
internal fun Elected(state: GameState, open: OpenAgenda) {
    val style = MaterialTheme.typography.titleMedium
    FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        state.talliedChoices().forEach { (choice, votes) ->
            Marked(state, (choice as? Choice.Player)?.seat, "${state.word(choice)} $votes", style)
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
        AgendaOutcome.ForAgainst, AgendaOutcome.ElectPlayer -> BoxWithConstraints {
            val choices = state.choices()
            val across = columns(choices.map { state.word(it) }, minOf(perRow, choices.size), constraints.maxWidth)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                choices.chunked(across).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { Option(state, it, it == chosen, Modifier.weight(1f)) { onChoose(it) } }
                        // The last line keeps the width of the others.
                        repeat(across - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }

        else -> {
            val named = state.choices()
            // A choice that was kept while the screen was away is shown again, or it could be cast unseen.
            var typed by remember(open) {
                mutableStateOf((chosen as? Choice.Named)?.takeIf { it !in named }?.name.orEmpty())
            }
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

/** How small a name in a tile may get before its column is given up, as a share of its size. */
private const val LEAST_NAME = 0.7f

/** As many as [most] columns, but no more than leave every name whole in its tile. */
@Composable
private fun columns(names: List<String>, most: Int, width: Int): Int {
    val style = MaterialTheme.typography.titleLarge
    val least = style.copy(fontSize = style.fontSize * LEAST_NAME)
    val measurer = rememberTextMeasurer()
    val (gap, around) = with(LocalDensity.current) {
        // The sides of a tile, the glyph and the space after it.
        8.dp.roundToPx() to (24 + 24 + 8).dp.roundToPx()
    }
    return (most downTo 2).firstOrNull { across ->
        val room = (width - gap * (across - 1)) / across - around
        names.all { measurer.holdsName(it, least, room) }
    } ?: 1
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
            WholeName(state.word(choice), MaterialTheme.typography.titleLarge)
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
