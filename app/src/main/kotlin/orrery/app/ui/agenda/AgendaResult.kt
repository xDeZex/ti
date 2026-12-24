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
import orrery.app.ui.design.LocalReadOnly
import orrery.app.ui.design.OrreryIcons
import orrery.app.ui.design.Padded
import orrery.app.ui.design.PrimaryButton
import orrery.app.ui.design.SeatChips
import orrery.app.ui.design.SeatGlyph
import orrery.app.ui.design.Section
import orrery.app.ui.design.Sheet
import orrery.game.SeatId
import orrery.game.agenda.Choice
import orrery.game.agenda.OpenAgenda
import orrery.game.agenda.agendasDone
import orrery.game.agenda.choices
import orrery.game.agenda.leading
import orrery.game.agenda.needsPointFor
import orrery.game.agenda.nonVoters
import orrery.game.agenda.onTable
import orrery.game.agenda.resolveAgenda
import orrery.game.agenda.tally
import orrery.game.agenda.word
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.round.speaker
import orrery.game.setup.nameOf
import orrery.game.setup.seat
import orrery.game.setup.seatsPlaying

/**
 * Everyone has voted: the votes, unless they stand [beside] this, the outcome to record, and what can still change the
 * votes.
 */
@Composable
internal fun Voted(
    state: GameState,
    open: OpenAgenda,
    onAct: (Command) -> Unit,
    busy: Boolean,
    onRide: (() -> Unit)?,
    onOpenBallot: (SeatId) -> Unit,
    beside: Boolean,
) {
    // An outcome waiting for who controls the planet, before it is recorded.
    var pending by remember(open) { mutableStateOf<Choice?>(null) }
    BackHandler(pending != null) { pending = null }
    val on = state.onTable()
    val votes = open.votes
    val record = { outcome: Choice ->
        if (state.needsPointFor()) pending = outcome else onAct { resolveAgenda(outcome, on = on, votes = votes) }
    }
    val elected = pending
    val leading = state.leading()
    // Also when everyone abstained, though For and Against then both lead with nothing.
    val nobody = state.tally().values.all { it == 0 }
    val winner = leading.singleOrNull().takeUnless { nobody }
    val speaker = state.nameOf(state.speaker())
    // Rows of a group: the votes and their menus, a rider, and those who are not asked.
    val rows = @Composable {
        if (!beside) CastVotes(state, open) { onOpenBallot(it.seat) }
        onRide?.let { RiderButton(it) }
        NonVoters(state, onOpenBallot)
    }
    val readOnly = LocalReadOnly.current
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
                WhoControls(state, elected, { seat -> onAct { resolveAgenda(elected, seat, on, votes) } }) {
                    pending = null
                }

            winner != null && !readOnly -> Section(null) {
                rows()
                OtherOutcomes(state, open, listOf(winner), record)
            }

            else -> {
                if (!readOnly) SpeakerDecides(state, open, leading, record)
                val titled = !beside && open.votes.isNotEmpty()
                if (titled || onRide != null || state.nonVoters().isNotEmpty()) {
                    Section("Votes".takeIf { titled }) { rows() }
                }
            }
        }
    }
}

/** A row of a group, for a table that counts aloud. */
@Composable
internal fun CountedButton(onCounted: () -> Unit, modifier: Modifier = Modifier) =
    ListRow("Counted at the table", onCounted, modifier, trailing = { Chevron() })

/** The outcome alone, of a vote nobody entered: any that can be, as the app knows of no votes. */
@Composable
internal fun CountedSheet(state: GameState, open: OpenAgenda, onAct: (Command) -> Unit, onClose: () -> Unit) {
    // An outcome waiting for who controls the planet, before it is recorded.
    var pending by remember { mutableStateOf<Choice?>(null) }
    val on = state.onTable()
    val votes = open.votes
    val elected = pending
    Sheet("Counted at the table", onClose) {
        Summary(state, open)
        if (elected != null) {
            WhoControls(state, elected, { seat -> onAct { resolveAgenda(elected, seat, on, votes) } }) {
                pending = null
            }
            return@Sheet
        }
        val record = { outcome: Choice ->
            if (state.needsPointFor()) pending = outcome else onAct { resolveAgenda(outcome, on = on, votes = votes) }
        }
        val offered = state.choices()
        Section(null) {
            offered.forEach { OutcomeRow(state, it, record) }
            if (open.isNamed()) NamedOutcome(state, open, offered, record)
        }
    }
}

/** What is voted on, and what the votes say. */
@Composable
private fun Verdict(state: GameState, open: OpenAgenda, winner: Choice?, nobody: Boolean) =
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val type = MaterialTheme.typography
        Text(title(open.name, state.agendasDone() + 1), style = type.headlineLarge)
        Summary(state, open)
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
    Section("The speaker decides") {
        offered.forEach { OutcomeRow(state, it, onRecord) }
        if (leading.isNotEmpty()) {
            OtherOutcomes(state, open, offered, onRecord)
        } else if (open.isNamed()) {
            NamedOutcome(state, open, offered, onRecord)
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
    others.forEach { OutcomeRow(state, it, onRecord) }
    if (open.isNamed()) NamedOutcome(state, open, offered + others, onRecord)
}

/** A name nobody voted for, typed in. */
@Composable
private fun NamedOutcome(state: GameState, open: OpenAgenda, known: List<Choice>, onRecord: (Choice) -> Unit) {
    var typed by remember(open) { mutableStateOf("") }
    Padded { NameEntry(state, typed, known) { typed = it } }
    if (typed.isNotBlank()) OutcomeRow(state, Choice.Named(typed.trim()), onRecord)
}

@Composable
private fun OutcomeRow(state: GameState, choice: Choice, onRecord: (Choice) -> Unit) {
    val seat = (choice as? Choice.Player)?.let { state.seat(it.seat) }
    ListRow("Record ${state.word(choice)}", { onRecord(choice) }, leading = seat?.let { { SeatGlyph(it.color) } })
}

@Composable
internal fun WhoControls(state: GameState, planet: Choice, onPoint: (SeatId?) -> Unit, onClose: () -> Unit) =
    Section("Who controls ${state.word(planet)}?", action = { IconAction(OrreryIcons.Close, "Close", onClose) }) {
        Padded { SeatChips(state.seatsPlaying(), { onPoint(it.id) }) }
        ListRow("Nobody", { onPoint(null) })
    }
