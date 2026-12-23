package orrery.app.ui.agenda

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.ActionPane
import orrery.app.ui.design.Chevron
import orrery.app.ui.design.IconAction
import orrery.app.ui.design.ListRow
import orrery.app.ui.design.OrreryIcons
import orrery.app.ui.design.Padded
import orrery.app.ui.design.PrimaryButton
import orrery.app.ui.design.SeatChips
import orrery.app.ui.design.SeatGlyph
import orrery.app.ui.design.Section
import orrery.game.SeatId
import orrery.game.agenda.Choice
import orrery.game.agenda.OpenAgenda
import orrery.game.agenda.agendaCards
import orrery.game.agenda.agendasDone
import orrery.game.agenda.choices
import orrery.game.agenda.leading
import orrery.game.agenda.needsPointFor
import orrery.game.agenda.resolveAgenda
import orrery.game.agenda.tally
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.round.speaker
import orrery.game.setup.nameOf
import orrery.game.setup.seat
import orrery.game.setup.seatsPlaying

/** Everyone has voted: [votes], unless they stand beside this, the outcome to record, and [more] that can change it. */
@Composable
internal fun Voted(
    state: GameState,
    open: OpenAgenda,
    onAct: (Command) -> Unit,
    busy: Boolean,
    votes: (@Composable () -> Unit)?,
    more: (@Composable () -> Unit)?,
) {
    // An outcome waiting for who controls the planet, before it is recorded.
    var pending by remember(open) { mutableStateOf<Choice?>(null) }
    BackHandler(pending != null) { pending = null }
    val record = { outcome: Choice ->
        if (state.needsPointFor()) pending = outcome else onAct { resolveAgenda(outcome) }
    }
    val elected = pending
    val leading = state.leading()
    // Also when everyone abstained, though For and Against then both lead with nothing.
    val nobody = state.tally().values.all { it == 0 }
    val winner = leading.singleOrNull().takeUnless { nobody }
    val speaker = state.nameOf(state.speaker())
    ActionPane(
        dock = if (winner != null && elected == null) {
            {
                Acts(null) {
                    PrimaryButton("Record ${state.word(winner)}", { record(winner) }, Modifier.fillMaxWidth())
                }
            }
        } else {
            null
        },
        hint = when {
            elected != null -> "Choose who controls ${state.word(elected)}"
            winner != null -> null
            nobody -> "No votes: $speaker, the speaker, decides"
            else -> "Tie: $speaker, the speaker, decides"
        },
        busy = busy,
    ) {
        Verdict(state, open, winner, nobody)
        when {
            elected != null ->
                WhoControls(state, elected, { seat -> onAct { resolveAgenda(elected, seat) } }) { pending = null }

            winner != null -> Section(null) {
                votes?.invoke()
                more?.invoke()
                OtherOutcomes(state, open, listOf(winner), record)
            }

            else -> {
                SpeakerDecides(state, open, leading, record)
                if (votes != null || more != null) {
                    Section("Votes".takeIf { votes != null }) {
                        votes?.invoke()
                        more?.invoke()
                    }
                }
            }
        }
    }
}

/** What is voted on, and what the votes say. */
@Composable
private fun Verdict(state: GameState, open: OpenAgenda, winner: Choice?, nobody: Boolean) =
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val type = MaterialTheme.typography
        Text(title(open.name, state.agendasDone() + 1), style = type.headlineLarge)
        open.card
            ?.let { id -> state.agendaCards("").firstOrNull { it.id == id } }
            ?.let { Text(it.summary, style = type.bodyMedium) }
        val counts = state.tally().values.sortedDescending()
        val says = when {
            winner != null && counts.size > 1 -> "${state.word(winner)} wins, ${counts[0]} to ${counts[1]}"
            winner != null -> "${state.word(winner)} wins with ${counts[0]}"
            nobody -> "No votes"
            else -> "Tie, ${counts[0]} to ${counts[1]}"
        }
        Marked(state, (winner as? Choice.Player)?.seat, says, type.headlineSmall)
        Riders(state, open)
    }

/** Among those [leading]; when nobody voted, anything. */
@Composable
private fun SpeakerDecides(state: GameState, open: OpenAgenda, leading: List<Choice>, onRecord: (Choice) -> Unit) {
    val offered = leading.ifEmpty { state.choices() }
    Section("Outcome") {
        offered.forEach { OutcomeRow(state, "Speaker: ", it, onRecord) }
        if (leading.isNotEmpty()) {
            OtherOutcomes(state, open, offered, onRecord)
        } else if (open.isNamed()) {
            NamedOutcome(state, open, "Speaker: ", offered, onRecord)
        }
    }
}

/** Rows of a group: any outcome besides those [offered] can be recorded too, as a card can change what votes say. */
@Composable
private fun OtherOutcomes(state: GameState, open: OpenAgenda, offered: List<Choice>, onRecord: (Choice) -> Unit) {
    val others = state.choices().filter { it !in offered }
    if (others.isEmpty() && !open.isNamed()) return
    var shown by remember(open) { mutableStateOf(false) }
    BackHandler(shown) { shown = false }
    ListRow(
        "Another outcome",
        { shown = !shown },
        trailing = {
            if (shown) Icon(OrreryIcons.ChevronDown, contentDescription = null, Modifier.size(20.dp)) else Chevron()
        },
    )
    if (!shown) return
    others.forEach { OutcomeRow(state, "Record ", it, onRecord) }
    if (open.isNamed()) NamedOutcome(state, open, "Record ", offered + others, onRecord)
}

/** A name nobody voted for, typed in. */
@Composable
private fun NamedOutcome(
    state: GameState,
    open: OpenAgenda,
    lead: String,
    known: List<Choice>,
    onRecord: (Choice) -> Unit,
) {
    var typed by remember(open) { mutableStateOf("") }
    Padded { NameEntry(state, typed, known) { typed = it } }
    if (typed.isNotBlank()) OutcomeRow(state, lead, Choice.Named(typed.trim()), onRecord)
}

@Composable
private fun OutcomeRow(state: GameState, lead: String, choice: Choice, onRecord: (Choice) -> Unit) {
    val seat = (choice as? Choice.Player)?.let { state.seat(it.seat) }
    ListRow(lead + state.word(choice), { onRecord(choice) }, leading = seat?.let { { SeatGlyph(it.color) } })
}

@Composable
private fun WhoControls(state: GameState, planet: Choice, onPoint: (SeatId?) -> Unit, onClose: () -> Unit) =
    Section("Who controls ${state.word(planet)}?", action = { IconAction(OrreryIcons.Close, "Close", onClose) }) {
        Padded { SeatChips(state.seatsPlaying(), { onPoint(it.id) }) }
        ListRow("Nobody", { onPoint(null) })
    }
